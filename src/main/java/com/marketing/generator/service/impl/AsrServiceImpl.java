package com.marketing.generator.service.impl;

import cn.hutool.json.JSONObject;
import com.marketing.generator.common.BusinessException;
import com.marketing.generator.config.AsrProperties;
import com.marketing.generator.config.StorageProperties;
import com.marketing.generator.dto.GenerateResult;
import com.marketing.generator.dto.RecognitionResult;
import com.marketing.generator.integration.asr.AsrDelta;
import com.marketing.generator.integration.asr.AsrErrorCode;
import com.marketing.generator.integration.asr.AsrException;
import com.marketing.generator.integration.asr.AsrProvider;
import com.marketing.generator.integration.asr.AsrProviderRegistry;
import com.marketing.generator.integration.asr.AsrRequest;
import com.marketing.generator.integration.asr.AsrResult;
import com.marketing.generator.service.AsrService;
import com.marketing.generator.service.FeaturePointsService;
import com.marketing.generator.service.GenTaskService;
import com.marketing.generator.service.PointsService;
import com.marketing.generator.service.RateLimitService;
import io.micrometer.core.instrument.MeterRegistry;
import jakarta.annotation.PreDestroy;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.io.InputStream;
import java.io.RandomAccessFile;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.Duration;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import java.util.UUID;
import java.util.concurrent.Executor;
import java.util.concurrent.Executors;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;

/**
 * 语音识别编排实现。
 * <p>
 * 供应商差异由 AsrProvider 吸收；本类只负责校验、计费、任务、限流、SSE 与清理。
 * 计费规则：成功扣费；上游失败/空语音退款；用户在上游调用开始后取消不退。
 */
@Slf4j
@Service
public class AsrServiceImpl implements AsrService {

    private static final DateTimeFormatter DATE_FMT = DateTimeFormatter.ofPattern("yyyyMMdd");
    private static final String FEATURE_CODE = "voice_asr";
    private static final String MODULE = "voice";
    private static final String PROVIDER_TAG = "unknown";
    private static final long SSE_TIMEOUT_MS = 120_000L;

    private final AsrProperties properties;
    private final AsrProviderRegistry providerRegistry;
    private final FeaturePointsService featurePointsService;
    private final PointsService pointsService;
    private final GenTaskService genTaskService;
    private final StorageProperties storageProperties;
    private final StringRedisTemplate redisTemplate;
    private final RateLimitService rateLimitService;
    private final MeterRegistry meterRegistry;
    private final Executor asrTaskExecutor;
    private final ScheduledExecutorService heartbeatExecutor = Executors.newSingleThreadScheduledExecutor(r -> {
        Thread thread = new Thread(r, "asr-sse-heartbeat");
        thread.setDaemon(true);
        return thread;
    });

    public AsrServiceImpl(AsrProperties properties,
                          AsrProviderRegistry providerRegistry,
                          FeaturePointsService featurePointsService,
                          PointsService pointsService,
                          GenTaskService genTaskService,
                          StorageProperties storageProperties,
                          StringRedisTemplate redisTemplate,
                          RateLimitService rateLimitService,
                          MeterRegistry meterRegistry,
                          @Qualifier("asrTaskExecutor") Executor asrTaskExecutor) {
        this.properties = properties;
        this.providerRegistry = providerRegistry;
        this.featurePointsService = featurePointsService;
        this.pointsService = pointsService;
        this.genTaskService = genTaskService;
        this.storageProperties = storageProperties;
        this.redisTemplate = redisTemplate;
        this.rateLimitService = rateLimitService;
        this.meterRegistry = meterRegistry;
        this.asrTaskExecutor = asrTaskExecutor;
    }

    @Override
    public RecognitionResult recognize(Long userId, MultipartFile audioFile, String language) {
        ensureFeatureEnabled();
        String ext = validateFile(audioFile);
        Path temp = saveTemp(audioFile, ext, "asr");
        long durationMs = estimateDurationMs(temp, ext);
        int actualCost = 0;
        Long taskId = null;
        try {
            actualCost = deduct(userId, "语音识别");
            taskId = genTaskService.createTask(userId, MODULE, "asr", FEATURE_CODE, "语音识别");
            AsrProvider provider = providerRegistry.current();
            AsrResult result = provider.recognize(new AsrRequest(
                    temp, mimeOf(ext), normalizeLanguage(language), durationMs,
                    userId, taskId, null));
            markSuccess(taskId, result.text(), buildMeta(result.provider(), result.model(),
                    result.durationMs(), result.latencyMs(), result.firstDeltaMs(), "success"));
            recordMetrics(result.provider(), result.model(), "success",
                    result.latencyMs(), result.durationMs(), result.firstDeltaMs());

            RecognitionResult vo = new RecognitionResult();
            vo.setText(result.text());
            return vo;
        } catch (AsrException e) {
            refund(userId, actualCost);
            markFailed(taskId, e.getMessage());
            recordMetrics(providerCode(), properties.getModel(), "failed", 0, durationMs, 0);
            log.warn("ASR 同步识别失败 userId={} taskId={} code={} detail={}",
                    userId, taskId, e.errorCode().code(), e.getMessage());
            throw toBusiness(e);
        } catch (RuntimeException e) {
            refund(userId, actualCost);
            markFailed(taskId, e.getMessage());
            throw e;
        } finally {
            deleteQuietly(temp);
        }
    }

    @Override
    public void streamRecognize(Long userId, MultipartFile audioFile, String language,
                                Long durationMs, SseEmitter emitter) {
        ensureStreamEnabled();
        ensureFeatureEnabled();
        rateLimit(userId);
        String ext = validateFile(audioFile);
        long duration = durationMs == null || durationMs <= 0 ? 0 : durationMs;
        if (duration > properties.getMaxUtteranceSeconds() * 1000L) {
            throw toBusiness(new AsrException(AsrErrorCode.AUDIO_TOO_LARGE,
                    "单句音频不能超过 " + properties.getMaxUtteranceSeconds() + " 秒"));
        }

        acquireConcurrency(userId);
        Path temp = null;
        int actualCost = 0;
        Long taskId = null;
        AtomicBoolean finished = new AtomicBoolean(false);
        AtomicBoolean cancelled = new AtomicBoolean(false);
        try {
            temp = saveTemp(audioFile, ext, "asr-stream");
            if (duration <= 0) {
                duration = estimateDurationMs(temp, ext);
            }
            actualCost = deduct(userId, "实时语音识别");
            taskId = genTaskService.createTask(userId, MODULE, "asr_stream", FEATURE_CODE, "实时语音识别");

            String finalLanguage = normalizeLanguage(language);
            Path finalTemp = temp;
            Long finalTaskId = taskId;
            int finalCost = actualCost;
            long finalDuration = duration;

            emitter.onTimeout(() -> {
                if (!finished.get()) {
                    cancelled.set(true);
                    log.warn("ASR SSE 超时 userId={} taskId={}", userId, finalTaskId);
                }
            });
            emitter.onError(ex -> {
                if (!finished.get()) {
                    cancelled.set(true);
                }
            });
            emitter.onCompletion(() -> {
                if (!finished.get()) {
                    cancelled.set(true);
                }
            });

            asrTaskExecutor.execute(() -> doStream(userId, finalTemp, ext, finalLanguage, finalDuration,
                    finalTaskId, finalCost, emitter, finished, cancelled));
        } catch (RejectedExecutionException e) {
            finished.set(true);
            refund(userId, actualCost);
            markFailed(taskId, "语音识别服务繁忙");
            releaseConcurrency(userId);
            deleteQuietly(temp);
            throw new BusinessException(429, "语音识别服务繁忙，请稍后再试");
        } catch (RuntimeException e) {
            finished.set(true);
            refund(userId, actualCost);
            markFailed(taskId, e.getMessage());
            releaseConcurrency(userId);
            deleteQuietly(temp);
            throw e;
        }
    }

    private void doStream(Long userId, Path temp, String ext, String language, long durationMs,
                          Long taskId, int actualCost, SseEmitter emitter,
                          AtomicBoolean finished, AtomicBoolean cancelled) {
        long start = System.currentTimeMillis();
        AtomicLong firstDelta = new AtomicLong(-1);
        StringBuilder fullText = new StringBuilder();
        String providerCode = providerCode();
        String model = properties.getModel();
        ScheduledFuture<?> heartbeatTask = null;
        try {
            heartbeatTask = heartbeatExecutor.scheduleAtFixedRate(() -> {
                if (finished.get()) {
                    return;
                }
                try {
                    emitter.send(SseEmitter.event().comment("ping"));
                } catch (Exception e) {
                    cancelled.set(true);
                }
            }, 15, 15, TimeUnit.SECONDS);

            AsrProvider provider = providerRegistry.current();
            providerCode = provider.provider();
            AsrRequest request = new AsrRequest(temp, mimeOf(ext), language, durationMs,
                    userId, taskId, cancelled::get);
            if (provider.capabilities().textStreaming()) {
                provider.streamRecognize(request, delta -> onDelta(emitter, delta, fullText, firstDelta, start));
            } else {
                // 供应商不支持文本流式时退化为同步识别，通过 SSE 一次性返回
                AsrResult result = provider.recognize(request);
                if (firstDelta.get() < 0) {
                    firstDelta.set(System.currentTimeMillis() - start);
                }
                fullText.append(result.text());
                sendDelta(emitter, new AsrDelta(1, result.text(), true), fullText.toString());
            }

            if (cancelled.get()) {
                markFailed(taskId, "用户已取消");
                recordMetrics(providerCode, model, "cancelled",
                        System.currentTimeMillis() - start, durationMs, firstDelta.get());
                return;
            }
            if (fullText.length() == 0) {
                throw new AsrException(AsrErrorCode.NO_SPEECH);
            }

            long latency = System.currentTimeMillis() - start;
            sendFinal(emitter, fullText.toString(), providerCode, model, durationMs, latency,
                    firstDelta.get(), taskId);
            markSuccess(taskId, fullText.toString(),
                    buildMeta(providerCode, model, durationMs, latency, firstDelta.get(), "success"));
            recordMetrics(providerCode, model, "success", latency, durationMs, firstDelta.get());
        } catch (AsrException e) {
            if (cancelled.get() || e.errorCode() == AsrErrorCode.CANCELLED) {
                markFailed(taskId, "用户已取消");
                recordMetrics(providerCode, model, "cancelled",
                        System.currentTimeMillis() - start, durationMs, firstDelta.get());
                return;
            }
            refund(userId, actualCost);
            markFailed(taskId, e.getMessage());
            sendError(emitter, e);
            recordMetrics(providerCode, model, "failed",
                    System.currentTimeMillis() - start, durationMs, firstDelta.get());
            log.warn("ASR 流式识别失败 userId={} taskId={} code={} detail={}",
                    userId, taskId, e.errorCode().code(), e.getMessage());
        } catch (RuntimeException e) {
            refund(userId, actualCost);
            markFailed(taskId, e.getMessage());
            sendError(emitter, new AsrException(AsrErrorCode.INTERNAL, e.getMessage()));
            recordMetrics(providerCode, model, "failed",
                    System.currentTimeMillis() - start, durationMs, firstDelta.get());
            log.error("ASR 流式识别异常 userId={} taskId={}", userId, taskId, e);
        } finally {
            if (heartbeatTask != null) {
                heartbeatTask.cancel(false);
            }
            finished.set(true);
            deleteQuietly(temp);
            releaseConcurrency(userId);
            try {
                emitter.complete();
            } catch (Exception ignored) {
                // 客户端已断开，忽略
            }
        }
    }

    private void onDelta(SseEmitter emitter, AsrDelta delta, StringBuilder fullText,
                         AtomicLong firstDelta, long start) {
        if (firstDelta.get() < 0) {
            firstDelta.set(System.currentTimeMillis() - start);
        }
        fullText.append(delta.text());
        sendDelta(emitter, delta, fullText.toString());
    }

    private void sendDelta(SseEmitter emitter, AsrDelta delta, String fullText) {
        JSONObject payload = new JSONObject();
        payload.set("seq", delta.seq());
        payload.set("text", delta.text());
        payload.set("fullText", fullText);
        safeSend(emitter, "delta", payload.toString());
    }

    private void sendFinal(SseEmitter emitter, String text, String provider, String model,
                           long durationMs, long latencyMs, long firstDeltaMs, Long taskId) {
        JSONObject payload = new JSONObject();
        payload.set("text", text);
        payload.set("provider", provider);
        payload.set("model", model);
        payload.set("durationMs", durationMs);
        payload.set("latencyMs", latencyMs);
        payload.set("firstDeltaMs", firstDeltaMs < 0 ? 0 : firstDeltaMs);
        payload.set("taskId", taskId);
        safeSend(emitter, "final", payload.toString());
    }

    private void sendError(SseEmitter emitter, AsrException e) {
        JSONObject payload = new JSONObject();
        payload.set("code", e.errorCode().code());
        payload.set("message", publicMessage(e));
        payload.set("retryable", e.errorCode().retryable());
        safeSend(emitter, "error", payload.toString());
    }

    private void safeSend(SseEmitter emitter, String eventName, String jsonData) {
        try {
            emitter.send(SseEmitter.event()
                    .name(eventName)
                    .data(jsonData, MediaType.APPLICATION_JSON));
        } catch (Exception e) {
            log.warn("ASR SSE 发送事件 [{}] 失败: {}", eventName, e.getMessage());
        }
    }

    private void ensureFeatureEnabled() {
        if (!featurePointsService.isFeatureEnabled(FEATURE_CODE)) {
            throw new BusinessException(403, "语音识别功能暂未开放");
        }
    }

    private void ensureStreamEnabled() {
        if (!properties.isStreamEnabled()) {
            throw new BusinessException(403, "实时语音识别暂未开放");
        }
    }

    private void rateLimit(Long userId) {
        if (!rateLimitService.allow("asr:user:" + userId, properties.getPerUserQpm(),
                Duration.ofMinutes(1))) {
            throw new BusinessException(429, "语音识别请求过于频繁，请稍后再试");
        }
        if (!rateLimitService.allow("asr:global", properties.getGlobalRpm(),
                Duration.ofMinutes(1))) {
            throw new BusinessException(429, "当前语音识别请求较多，请稍后再试");
        }
    }

    private void acquireConcurrency(Long userId) {
        int limit = Math.max(1, properties.getPerUserConcurrency());
        String key = "asr:active:" + userId;
        try {
            Long count = redisTemplate.opsForValue().increment(key);
            if (count != null && count == 1L) {
                redisTemplate.expire(key, Duration.ofMillis(SSE_TIMEOUT_MS + 30_000L));
            }
            if (count != null && count > limit) {
                redisTemplate.opsForValue().decrement(key);
                throw new BusinessException(429, "已有正在进行的语音识别，请稍后再试");
            }
        } catch (BusinessException e) {
            throw e;
        } catch (Exception e) {
            log.warn("ASR 并发锁 Redis 不可用，放行请求 userId={}: {}", userId, e.getMessage());
        }
    }

    private void releaseConcurrency(Long userId) {
        String key = "asr:active:" + userId;
        try {
            Long count = redisTemplate.opsForValue().decrement(key);
            if (count != null && count <= 0) {
                redisTemplate.delete(key);
            }
        } catch (Exception e) {
            log.warn("ASR 并发锁释放失败 userId={}: {}", userId, e.getMessage());
        }
    }

    private String validateFile(MultipartFile audioFile) {
        if (audioFile == null || audioFile.isEmpty()) {
            throw new BusinessException(400, "音频文件不能为空");
        }
        String originalName = audioFile.getOriginalFilename();
        if (originalName == null || originalName.isBlank()) {
            throw new BusinessException(400, "音频文件名无效");
        }
        String ext = extensionOf(originalName);
        if (!"wav".equals(ext) && !"mp3".equals(ext)) {
            throw toBusiness(new AsrException(AsrErrorCode.UNSUPPORTED_FORMAT));
        }
        if (audioFile.getSize() > properties.getMaxAudioBytes()) {
            throw toBusiness(new AsrException(AsrErrorCode.AUDIO_TOO_LARGE,
                    "音频文件不能超过 " + properties.getMaxAudioBytes() + " 字节"));
        }
        validateHeader(audioFile, ext);
        return ext;
    }

    private void validateHeader(MultipartFile audioFile, String ext) {
        try (InputStream input = audioFile.getInputStream()) {
            byte[] head = input.readNBytes(12);
            if ("wav".equals(ext)) {
                boolean valid = head.length >= 12
                        && head[0] == 'R' && head[1] == 'I' && head[2] == 'F' && head[3] == 'F'
                        && head[8] == 'W' && head[9] == 'A' && head[10] == 'V' && head[11] == 'E';
                if (!valid) {
                    throw toBusiness(new AsrException(AsrErrorCode.INVALID_AUDIO,
                            "WAV 文件头无效，请重新录音或转换"));
                }
            } else if ("mp3".equals(ext)) {
                boolean id3 = head.length >= 3
                        && head[0] == 'I' && head[1] == 'D' && head[2] == '3';
                boolean frame = head.length >= 2
                        && (head[0] & 0xFF) == 0xFF && (head[1] & 0xE0) == 0xE0;
                if (!id3 && !frame) {
                    throw toBusiness(new AsrException(AsrErrorCode.INVALID_AUDIO,
                            "MP3 文件头无效，请重新上传"));
                }
            }
        } catch (AsrException e) {
            throw e;
        } catch (BusinessException e) {
            throw e;
        } catch (Exception e) {
            throw new BusinessException(500, "读取音频文件失败: " + e.getMessage());
        }
    }

    private Path saveTemp(MultipartFile audioFile, String ext, String folder) {
        String date = LocalDate.now().format(DATE_FMT);
        Path dir = Paths.get(storageProperties.getUploadDir(), "voice", folder, date);
        try {
            Files.createDirectories(dir);
            Path target = dir.resolve(UUID.randomUUID().toString().replace("-", "") + "." + ext);
            audioFile.transferTo(target.toFile());
            return target;
        } catch (Exception e) {
            throw new BusinessException(500, "保存音频文件失败: " + e.getMessage());
        }
    }

    private int deduct(Long userId, String remark) {
        int cost = featurePointsService.getCost(FEATURE_CODE);
        if (cost <= 0) {
            return 0;
        }
        return pointsService.deductWithActual(userId, cost, null, MODULE, remark, MODULE);
    }

    private void refund(Long userId, int actualCost) {
        if (actualCost > 0) {
            pointsService.recharge(userId, actualCost, "生成失败退还积分", null, FEATURE_CODE);
        }
    }

    private void markSuccess(Long taskId, String text, String meta) {
        if (taskId == null) {
            return;
        }
        try {
            genTaskService.markSuccess(taskId, GenerateResult.builder()
                    .content(text)
                    .message(meta)
                    .build());
        } catch (Exception e) {
            log.warn("标记 ASR 任务成功状态异常 taskId={}: {}", taskId, e.getMessage());
        }
    }

    private void markFailed(Long taskId, String message) {
        if (taskId != null) {
            try {
                genTaskService.markFailed(taskId, message);
            } catch (Exception e) {
                log.warn("标记 ASR 任务失败状态异常 taskId={}: {}", taskId, e.getMessage());
            }
        }
    }

    private void deleteQuietly(Path path) {
        if (path == null) {
            return;
        }
        try {
            Files.deleteIfExists(path);
        } catch (Exception e) {
            log.warn("删除 ASR 临时音频失败 path={}: {}", path, e.getMessage());
        }
    }

    private long estimateDurationMs(Path file, String ext) {
        if (!"wav".equals(ext)) {
            return 0;
        }
        try (RandomAccessFile raf = new RandomAccessFile(file.toFile(), "r")) {
            byte[] header = new byte[44];
            if (raf.read(header) < 44) {
                return 0;
            }
            if (header[0] != 'R' || header[1] != 'I' || header[2] != 'F' || header[3] != 'F') {
                return 0;
            }
            ByteBuffer buffer = ByteBuffer.wrap(header).order(ByteOrder.LITTLE_ENDIAN);
            int byteRate = buffer.getInt(28);
            int dataSize = buffer.getInt(40);
            if (byteRate <= 0 || dataSize <= 0) {
                return 0;
            }
            return (long) dataSize * 1000L / byteRate;
        } catch (Exception e) {
            return 0;
        }
    }

    private String buildMeta(String provider, String model, long durationMs, long latencyMs,
                             long firstDeltaMs, String status) {
        JSONObject meta = new JSONObject();
        meta.set("provider", provider);
        meta.set("model", model);
        meta.set("durationMs", durationMs);
        meta.set("latencyMs", latencyMs);
        meta.set("firstDeltaMs", firstDeltaMs < 0 ? 0 : firstDeltaMs);
        meta.set("status", status);
        return meta.toString();
    }

    private void recordMetrics(String provider, String model, String status,
                               long latencyMs, long durationMs, long firstDeltaMs) {
        try {
            meterRegistry.counter("marketgen.asr.requests",
                    "provider", provider, "model", model, "status", status).increment();
            if (latencyMs > 0) {
                meterRegistry.timer("marketgen.asr.latency",
                        "provider", provider, "model", model).record(latencyMs, java.util.concurrent.TimeUnit.MILLISECONDS);
            }
            if (firstDeltaMs > 0) {
                meterRegistry.timer("marketgen.asr.first_delta",
                        "provider", provider, "model", model).record(firstDeltaMs, java.util.concurrent.TimeUnit.MILLISECONDS);
            }
            if (durationMs > 0) {
                meterRegistry.summary("marketgen.asr.audio_duration",
                        "provider", provider, "model", model).record(durationMs);
            }
        } catch (Exception e) {
            log.debug("记录 ASR 指标失败: {}", e.getMessage());
        }
    }

    private BusinessException toBusiness(AsrException e) {
        return new BusinessException(e.errorCode().httpStatus(), publicMessage(e));
    }

    private String publicMessage(AsrException e) {
        AsrErrorCode code = e.errorCode();
        if (code == AsrErrorCode.INVALID_AUDIO
                || code == AsrErrorCode.UNSUPPORTED_FORMAT
                || code == AsrErrorCode.AUDIO_TOO_LARGE
                || code == AsrErrorCode.NO_SPEECH
                || code == AsrErrorCode.RATE_LIMITED) {
            return e.getMessage();
        }
        return code.defaultMessage();
    }

    private String normalizeLanguage(String language) {
        String lang = language;
        if (lang == null || lang.isBlank()) {
            lang = properties.getLanguage();
        }
        if (lang == null) {
            return "auto";
        }
        lang = lang.toLowerCase(Locale.ROOT);
        return "zh".equals(lang) || "en".equals(lang) || "auto".equals(lang) ? lang : "auto";
    }

    private String extensionOf(String fileName) {
        int index = fileName.lastIndexOf('.');
        return index < 0 ? "" : fileName.substring(index + 1).toLowerCase(Locale.ROOT);
    }

    private String mimeOf(String ext) {
        return "mp3".equals(ext) ? "audio/mpeg" : "audio/wav";
    }

    private String providerCode() {
        try {
            return providerRegistry.current().provider();
        } catch (Exception e) {
            return PROVIDER_TAG;
        }
    }

    @PreDestroy
    public void shutdown() {
        heartbeatExecutor.shutdownNow();
    }
}
