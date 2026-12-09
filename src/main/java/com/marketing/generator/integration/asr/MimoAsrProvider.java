package com.marketing.generator.integration.asr;

import cn.hutool.json.JSONArray;
import cn.hutool.json.JSONObject;
import cn.hutool.json.JSONUtil;
import com.marketing.generator.common.BusinessException;
import com.marketing.generator.config.AsrProperties;
import com.marketing.generator.service.ApiKeyService;
import jakarta.annotation.PreDestroy;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.HttpTimeoutException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.Base64;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;

/**
 * 小米 MiMo ASR 适配器。
 * <p>
 * 能力边界：MiMo 只接受整段 wav/mp3 的 Base64，流式模式是“上传完成后流式返回文本”，
 * 不支持浏览器音频帧直传。因此这里实现同步识别与文本流式识别，
 * 帧流扩展点由 {@link #openRealtimeSession} 默认拒绝。
 */
@Slf4j
@Component
public class MimoAsrProvider implements AsrProvider {

    private static final String PROVIDER_CODE = "mimo";
    private static final String API_KEY_PROVIDER = "xiaomi_mimo";
    private static final Set<String> SUPPORTED_FORMATS = Set.of("wav", "mp3");
    private static final Set<String> SUPPORTED_LANGUAGES = Set.of("auto", "zh", "en");

    private final ApiKeyService apiKeyService;
    private final AsrProperties properties;
    private final HttpClient httpClient;
    private final ScheduledExecutorService watchdog = Executors.newSingleThreadScheduledExecutor(r -> {
        Thread thread = new Thread(r, "mimo-asr-watchdog");
        thread.setDaemon(true);
        return thread;
    });

    public MimoAsrProvider(ApiKeyService apiKeyService, AsrProperties properties) {
        this.apiKeyService = apiKeyService;
        this.properties = properties;
        this.httpClient = HttpClient.newBuilder()
                .connectTimeout(Duration.ofMillis(properties.getConnectTimeoutMs()))
                .build();
    }

    @Override
    public String provider() {
        return PROVIDER_CODE;
    }

    @Override
    public AsrCapabilities capabilities() {
        return new AsrCapabilities(true, false, false,
                SUPPORTED_FORMATS, properties.getMaxAudioBytes(), SUPPORTED_LANGUAGES);
    }

    @Override
    public AsrResult recognize(AsrRequest request) {
        validate(request);
        String body = buildBody(request, false);
        long start = System.currentTimeMillis();
        List<String> keys = enabledKeys();
        AsrException lastAuth = null;

        for (int i = 0; i < keys.size(); i++) {
            try {
                HttpResponse<String> response = httpClient.send(
                        newRequest(keys.get(i), body, false),
                        HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
                int status = response.statusCode();
                if (status == 401 || status == 403) {
                    lastAuth = new AsrException(AsrErrorCode.UPSTREAM_AUTH,
                            "MiMo 鉴权失败(HTTP " + status + ")");
                    if (i < keys.size() - 1) {
                        log.warn("MiMo ASR 鉴权失败, 尝试下一个 Key ({}/{}), 尾号={}",
                                i + 1, keys.size(), tailOf(keys.get(i)));
                        continue;
                    }
                    throw lastAuth;
                }
                if (status < 200 || status >= 300) {
                    throw mapStatus(status, response.body());
                }
                String text;
                try {
                    text = MimoAsrStreamParser.extractText(JSONUtil.parseObj(response.body()));
                } catch (AsrException e) {
                    throw e;
                } catch (Exception e) {
                    throw new AsrException(AsrErrorCode.UPSTREAM_ERROR,
                            "MiMo ASR 响应解析失败: " + e.getMessage());
                }
                if (text == null || text.isBlank()) {
                    throw new AsrException(AsrErrorCode.NO_SPEECH);
                }
                long latency = System.currentTimeMillis() - start;
                log.info("MiMo ASR 同步完成 userId={} taskId={} durationMs={} latencyMs={} textChars={}",
                        request.userId(), request.taskId(), request.durationMs(), latency, text.length());
                return new AsrResult(text.trim(), PROVIDER_CODE, properties.getModel(),
                        request.durationMs(), latency, latency);
            } catch (HttpTimeoutException e) {
                throw new AsrException(AsrErrorCode.UPSTREAM_TIMEOUT, "MiMo ASR 请求超时");
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new AsrException(AsrErrorCode.UPSTREAM_ERROR, "MiMo ASR 调用被中断");
            } catch (IOException e) {
                throw new AsrException(AsrErrorCode.UPSTREAM_ERROR,
                        "MiMo ASR 网络异常: " + e.getMessage());
            }
        }
        throw lastAuth != null ? lastAuth : new AsrException(AsrErrorCode.UPSTREAM_AUTH);
    }

    @Override
    public void streamRecognize(AsrRequest request, AsrDeltaListener listener) {
        validate(request);
        String body = buildBody(request, true);
        List<String> keys = enabledKeys();
        AsrException lastAuth = null;

        for (int i = 0; i < keys.size(); i++) {
            AtomicBoolean emitted = new AtomicBoolean(false);
            try {
                streamWithKey(request, keys.get(i), body, listener, emitted);
                return;
            } catch (AsrException e) {
                if (request.isCancelled()) {
                    throw new AsrException(AsrErrorCode.CANCELLED);
                }
                // 只有在尚未输出任何文本时才允许换 Key，避免重复输出
                if (e.errorCode() == AsrErrorCode.UPSTREAM_AUTH
                        && !emitted.get() && i < keys.size() - 1) {
                    lastAuth = e;
                    log.warn("MiMo ASR 流式鉴权失败, 尝试下一个 Key ({}/{}), 尾号={}",
                            i + 1, keys.size(), tailOf(keys.get(i)));
                    continue;
                }
                throw e;
            }
        }
        throw lastAuth != null ? lastAuth : new AsrException(AsrErrorCode.UPSTREAM_AUTH);
    }

    private void streamWithKey(AsrRequest request, String apiKey, String body,
                               AsrDeltaListener listener, AtomicBoolean emitted) {
        HttpResponse<InputStream> response;
        try {
            response = httpClient.send(newRequest(apiKey, body, true),
                    HttpResponse.BodyHandlers.ofInputStream());
        } catch (HttpTimeoutException e) {
            throw new AsrException(AsrErrorCode.UPSTREAM_TIMEOUT, "MiMo ASR 请求超时");
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new AsrException(AsrErrorCode.UPSTREAM_ERROR, "MiMo ASR 调用被中断");
        } catch (IOException e) {
            throw new AsrException(AsrErrorCode.UPSTREAM_ERROR,
                    "MiMo ASR 网络异常: " + e.getMessage());
        }

        int status = response.statusCode();
        if (status < 200 || status >= 300) {
            String errorBody = readLimited(response.body());
            if (status == 401 || status == 403) {
                throw new AsrException(AsrErrorCode.UPSTREAM_AUTH,
                        "MiMo 鉴权失败(HTTP " + status + ")");
            }
            throw mapStatus(status, errorBody);
        }

        InputStream input = response.body();
        AtomicBoolean idleTimedOut = new AtomicBoolean(false);
        AtomicLong lastActivity = new AtomicLong(System.currentTimeMillis());
        long idleMs = Math.max(5_000L, properties.getIdleTimeoutMs());
        // 同时负责取消检测：客户端断开后 1 秒内关闭上游连接，避免继续占用线程
        ScheduledFuture<?> watchdogTask = watchdog.scheduleAtFixedRate(() -> {
            if (request.isCancelled()) {
                closeQuietly(input);
                return;
            }
            if (System.currentTimeMillis() - lastActivity.get() > idleMs) {
                idleTimedOut.set(true);
                closeQuietly(input);
            }
        }, 500L, 1_000L, TimeUnit.MILLISECONDS);

        MimoAsrStreamParser parser = new MimoAsrStreamParser();
        try (BufferedReader reader = new BufferedReader(
                new InputStreamReader(input, StandardCharsets.UTF_8))) {
            String line;
            while ((line = reader.readLine()) != null) {
                lastActivity.set(System.currentTimeMillis());
                if (request.isCancelled()) {
                    throw new AsrException(AsrErrorCode.CANCELLED);
                }
                parser.acceptLine(line, delta -> {
                    emitted.set(true);
                    listener.onDelta(delta);
                });
            }
        } catch (AsrException e) {
            throw e;
        } catch (IOException e) {
            if (request.isCancelled()) {
                throw new AsrException(AsrErrorCode.CANCELLED);
            }
            if (idleTimedOut.get() || e instanceof HttpTimeoutException) {
                throw new AsrException(AsrErrorCode.UPSTREAM_TIMEOUT, "MiMo ASR 流式读取超时");
            }
            throw new AsrException(AsrErrorCode.UPSTREAM_ERROR,
                    "MiMo ASR 流式读取失败: " + e.getMessage());
        } finally {
            watchdogTask.cancel(false);
            closeQuietly(input);
        }

        if (request.isCancelled()) {
            throw new AsrException(AsrErrorCode.CANCELLED);
        }
        if (!parser.hasEmitted() || parser.text().isBlank()) {
            throw new AsrException(AsrErrorCode.NO_SPEECH);
        }
    }

    private HttpRequest newRequest(String apiKey, String body, boolean stream) {
        return HttpRequest.newBuilder(URI.create(properties.getBaseUrl()))
                .header("Authorization", "Bearer " + apiKey)
                .header("Content-Type", "application/json")
                .header("Accept", stream ? "text/event-stream" : "application/json")
                .timeout(Duration.ofMillis(properties.getStreamTimeoutMs()))
                .POST(HttpRequest.BodyPublishers.ofString(body, StandardCharsets.UTF_8))
                .build();
    }

    private String buildBody(AsrRequest request, boolean stream) {
        byte[] bytes;
        try {
            bytes = Files.readAllBytes(request.audioFile());
        } catch (IOException e) {
            throw new AsrException(AsrErrorCode.INTERNAL, "读取音频文件失败: " + e.getMessage());
        }
        String extension = extensionOf(request.audioFile());
        String mime = request.mimeType() == null || request.mimeType().isBlank()
                ? ("mp3".equals(extension) ? "audio/mpeg" : "audio/wav")
                : request.mimeType();
        String base64 = Base64.getEncoder().encodeToString(bytes);

        JSONObject inputAudio = new JSONObject();
        inputAudio.set("data", "data:" + mime + ";base64," + base64);
        JSONObject contentItem = new JSONObject();
        contentItem.set("type", "input_audio");
        contentItem.set("input_audio", inputAudio);
        JSONArray content = new JSONArray();
        content.add(contentItem);

        JSONObject userMessage = new JSONObject();
        userMessage.set("role", "user");
        userMessage.set("content", content);
        JSONArray messages = new JSONArray();
        messages.add(userMessage);

        JSONObject asrOptions = new JSONObject();
        asrOptions.set("language", normalizeLanguage(request.language()));

        JSONObject body = new JSONObject();
        body.set("model", properties.getModel());
        body.set("messages", messages);
        body.set("asr_options", asrOptions);
        body.set("stream", stream);
        return body.toString();
    }

    private void validate(AsrRequest request) {
        if (request == null || request.audioFile() == null) {
            throw new AsrException(AsrErrorCode.INVALID_AUDIO, "音频文件不能为空");
        }
        if (request.isCancelled()) {
            throw new AsrException(AsrErrorCode.CANCELLED);
        }
        Path file = request.audioFile();
        if (!Files.exists(file)) {
            throw new AsrException(AsrErrorCode.INVALID_AUDIO, "音频文件不存在");
        }
        long size;
        try {
            size = Files.size(file);
        } catch (IOException e) {
            throw new AsrException(AsrErrorCode.INTERNAL, "读取音频大小失败: " + e.getMessage());
        }
        if (size <= 0) {
            throw new AsrException(AsrErrorCode.INVALID_AUDIO, "音频文件为空");
        }
        if (size > properties.getMaxAudioBytes()) {
            throw new AsrException(AsrErrorCode.AUDIO_TOO_LARGE,
                    "音频文件超过 " + properties.getMaxAudioBytes() + " 字节");
        }
        if (!SUPPORTED_FORMATS.contains(extensionOf(file))) {
            throw new AsrException(AsrErrorCode.UNSUPPORTED_FORMAT);
        }
        if (request.durationMs() > properties.getMaxUtteranceSeconds() * 1000L) {
            throw new AsrException(AsrErrorCode.AUDIO_TOO_LARGE,
                    "单句音频不能超过 " + properties.getMaxUtteranceSeconds() + " 秒");
        }
    }

    private List<String> enabledKeys() {
        try {
            List<String> keys = apiKeyService.getEnabledKeys(API_KEY_PROVIDER);
            if (keys == null || keys.isEmpty()) {
                throw new AsrException(AsrErrorCode.UPSTREAM_AUTH, "未配置可用的 MiMo API Key");
            }
            return keys;
        } catch (AsrException e) {
            throw e;
        } catch (BusinessException e) {
            throw new AsrException(AsrErrorCode.UPSTREAM_AUTH, e.getMessage());
        } catch (RuntimeException e) {
            throw new AsrException(AsrErrorCode.UPSTREAM_ERROR, "获取 MiMo API Key 失败");
        }
    }

    private AsrException mapStatus(int status, String body) {
        String detail = "MiMo ASR HTTP " + status;
        String upstreamMessage = parseErrorMessage(body);
        if (upstreamMessage != null && !upstreamMessage.isBlank()) {
            detail += ": " + upstreamMessage;
        }
        if (status == 400 || status == 415 || status == 422) {
            return new AsrException(AsrErrorCode.INVALID_AUDIO, detail);
        }
        if (status == 413) {
            return new AsrException(AsrErrorCode.AUDIO_TOO_LARGE, detail);
        }
        if (status == 429) {
            return new AsrException(AsrErrorCode.RATE_LIMITED, detail);
        }
        if (status == 408 || status == 504) {
            return new AsrException(AsrErrorCode.UPSTREAM_TIMEOUT, detail);
        }
        if (status == 401 || status == 403) {
            return new AsrException(AsrErrorCode.UPSTREAM_AUTH, detail);
        }
        return new AsrException(AsrErrorCode.UPSTREAM_ERROR, detail);
    }

    private String parseErrorMessage(String body) {
        if (body == null || body.isBlank()) {
            return null;
        }
        try {
            JSONObject obj = JSONUtil.parseObj(body);
            JSONObject error = obj.getJSONObject("error");
            if (error != null) {
                return error.getStr("message");
            }
            return obj.getStr("message");
        } catch (Exception e) {
            return body.length() > 200 ? body.substring(0, 200) : body;
        }
    }

    private String readLimited(InputStream stream) {
        if (stream == null) {
            return "";
        }
        try (InputStream input = stream) {
            byte[] bytes = input.readNBytes(1024);
            String text = new String(bytes, StandardCharsets.UTF_8);
            return text.length() > 500 ? text.substring(0, 500) : text;
        } catch (IOException e) {
            return "";
        }
    }

    private void closeQuietly(InputStream stream) {
        if (stream == null) {
            return;
        }
        try {
            stream.close();
        } catch (IOException ignored) {
            // 关闭异常不影响主流程
        }
    }

    private String normalizeLanguage(String language) {
        String lang = language;
        if (lang == null || lang.isBlank()) {
            lang = properties.getLanguage();
        }
        if (lang == null || !SUPPORTED_LANGUAGES.contains(lang)) {
            return "auto";
        }
        return lang.toLowerCase(Locale.ROOT);
    }

    private String extensionOf(Path file) {
        String name = file.getFileName().toString().toLowerCase(Locale.ROOT);
        int index = name.lastIndexOf('.');
        return index < 0 ? "" : name.substring(index + 1);
    }

    private String tailOf(String key) {
        return key == null || key.length() < 4 ? "****" : key.substring(key.length() - 4);
    }

    @PreDestroy
    public void shutdown() {
        watchdog.shutdownNow();
    }
}
