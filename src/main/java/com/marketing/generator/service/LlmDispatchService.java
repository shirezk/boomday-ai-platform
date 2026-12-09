package com.marketing.generator.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.marketing.generator.common.BusinessException;
import com.marketing.generator.entity.LlmCallLog;
import com.marketing.generator.entity.SysLlmModel;
import com.marketing.generator.integration.llm.LlmMessage;
import com.marketing.generator.integration.llm.LlmProvider;
import com.marketing.generator.integration.llm.LlmResult;
import com.marketing.generator.mapper.LlmCallLogMapper;
import com.marketing.generator.mapper.SysLlmModelMapper;
import io.micrometer.core.instrument.MeterRegistry;
import jakarta.annotation.PreDestroy;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;
import java.util.function.Supplier;

/**
 * LLM 调度入口：只做编排，具体厂商调用由 {@link LlmProvider} 完成。
 * <p>
 * 能力：
 * <ul>
 *   <li>按 fallback_model_id 组成 fallback 链（最多 3 层）</li>
 *   <li>熔断：连续失败后短期跳过该模型</li>
 *   <li>超时：按 timeout_ms 控制，避免长阻塞</li>
 *   <li>并发限制：按 concurrent_limit 控制单模型并发</li>
 *   <li>调用日志与平均响应时间回写</li>
 * </ul>
 */
@Slf4j
@Component
public class LlmDispatchService {

    private static final long CACHE_TTL_MS = 60_000L;
    private static final int DEFAULT_TIMEOUT_MS = 60_000;
    private static final int DEFAULT_CONCURRENT_LIMIT = 4;
    private static final int MAX_CHAIN_DEPTH = 3;

    private final SysLlmModelMapper sysLlmModelMapper;
    private final LlmCallLogMapper llmCallLogMapper;
    private final LlmCircuitBreaker circuitBreaker;
    private final MeterRegistry meterRegistry;
    private final LlmCostService llmCostService;
    private final Map<String, LlmProvider> providers = new HashMap<>();
    private final Map<String, CacheEntry> cache = new java.util.concurrent.ConcurrentHashMap<>();
    private final Map<Long, Semaphore> semaphores = new java.util.concurrent.ConcurrentHashMap<>();
    private final ExecutorService callExecutor = Executors.newCachedThreadPool(r -> {
        Thread t = new Thread(r, "llm-call");
        t.setDaemon(true);
        return t;
    });

    @Value("${app.llm.concurrent-acquire-ms:2000}")
    private long concurrentAcquireMs = 2000L;

    /** 生成类调用最短超时：模型配置默认 30s 对长输出偏短，避免正常生成被误判超时返回 504 */
    @Value("${app.llm.min-call-timeout-ms:120000}")
    private long minCallTimeoutMs = 120_000L;

    /** 全局默认文本模型：调用方未指定模型时使用 */
    @Value("${app.llm.default-model:deepseek-v4-flash}")
    private String defaultModelCode;

    /** 全局降级模型：默认模型不可用时自动接管 */
    @Value("${app.llm.fallback-model:deepseek-chat}")
    private String fallbackModelCode;

    public LlmDispatchService(SysLlmModelMapper sysLlmModelMapper,
                              LlmCallLogMapper llmCallLogMapper,
                              LlmCircuitBreaker circuitBreaker,
                              MeterRegistry meterRegistry,
                              LlmCostService llmCostService,
                              List<LlmProvider> providerList) {
        this.sysLlmModelMapper = sysLlmModelMapper;
        this.llmCallLogMapper = llmCallLogMapper;
        this.circuitBreaker = circuitBreaker;
        this.meterRegistry = meterRegistry;
        this.llmCostService = llmCostService;
        if (providerList != null) {
            providerList.forEach(p -> providers.put(p.provider(), p));
        }
    }

    public String chat(String modelCode, String systemPrompt, String userPrompt) {
        return chat(modelCode, systemPrompt, userPrompt, "chat", false);
    }

    public String chat(String modelCode, String systemPrompt, String userPrompt, String scene) {
        return chat(modelCode, systemPrompt, userPrompt, scene, false);
    }

    /**
     * 轻量探活：使用极短提示词并关闭思考模式，仅验证模型连通性，
     * 避免健康检查周期性消耗大量 token。
     */
    public String probe(String modelCode) {
        return chat(modelCode, "ping", "test", "health", true);
    }

    private String chat(String modelCode, String systemPrompt, String userPrompt,
                        String scene, boolean lightweight) {
        List<SysLlmModel> chain = resolveChain(modelCode, !lightweight);
        BusinessException lastError = null;
        for (SysLlmModel model : chain) {
            if (!circuitBreaker.allow(model.getCode())) {
                log.warn("模型熔断中，跳过 modelCode={}", model.getCode());
                countSkipped(model, "circuit_open");
                lastError = new BusinessException(503, "模型暂时不可用: " + model.getCode());
                continue;
            }
            Semaphore semaphore = semaphores.computeIfAbsent(model.getId(),
                    id -> new Semaphore(limitOf(model), true));
            boolean acquired;
            try {
                acquired = semaphore.tryAcquire(concurrentAcquireMs, TimeUnit.MILLISECONDS);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new BusinessException(500, "模型调用等待被中断");
            }
            if (!acquired) {
                log.warn("模型并发已满，跳过 modelCode={}", model.getCode());
                countSkipped(model, "concurrency_limit");
                lastError = new BusinessException(503, "模型并发已满: " + model.getCode());
                continue;
            }
            long start = System.currentTimeMillis();
            try {
                LlmResult result = lightweight
                        ? invokeWithTimeout(model, () -> requireProvider(model).probe(model), false)
                        : invokeWithTimeout(model,
                                () -> requireProvider(model).chatWithUsage(model, systemPrompt, userPrompt), true);
                long elapsed = System.currentTimeMillis() - start;
                circuitBreaker.onSuccess(model.getCode());
                recordCall(model, scene, true, elapsed, null, result);
                updateAvgResponse(model, elapsed);
                recordMetrics(model, true, elapsed);
                return result.content();
            } catch (Exception e) {
                long elapsed = System.currentTimeMillis() - start;
                circuitBreaker.onFailure(model.getCode());
                recordCall(model, scene, false, elapsed, e.getMessage(), null);
                recordMetrics(model, false, elapsed);
                log.warn("模型调用失败 modelCode={} provider={}: {}", model.getCode(), model.getProvider(), e.getMessage());
                lastError = new BusinessException(500, "模型调用失败[" + model.getCode() + "]: " + e.getMessage());
            } finally {
                semaphore.release();
            }
        }
        throw lastError != null ? lastError : new BusinessException(500, "LLM模型未配置或未启用: " + modelCode);
    }

    /**
     * 流式对话（消息模式）：走同一套熔断/并发/计量/日志网关，逐段回调 onDelta。
     * 适用于智能客服等长连接场景，不使用模型级短超时（由 Provider 自身 HTTP 超时控制）。
     */
    public LlmResult streamChat(String modelCode, List<LlmMessage> messages, String scene, Consumer<String> onDelta) {
        List<SysLlmModel> chain = resolveChain(modelCode, true);
        BusinessException lastError = null;
        // 已经向客户端输出过内容后不再降级，避免两个模型的片段拼接造成重复
        boolean[] emitted = {false};
        for (SysLlmModel model : chain) {
            if (!circuitBreaker.allow(model.getCode())) {
                log.warn("模型熔断中，跳过流式调用 modelCode={}", model.getCode());
                countSkipped(model, "circuit_open");
                lastError = new BusinessException(503, "模型暂时不可用: " + model.getCode());
                continue;
            }
            Semaphore semaphore = semaphores.computeIfAbsent(model.getId(),
                    id -> new Semaphore(limitOf(model), true));
            boolean acquired;
            try {
                acquired = semaphore.tryAcquire(concurrentAcquireMs, TimeUnit.MILLISECONDS);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new BusinessException(500, "模型调用等待被中断");
            }
            if (!acquired) {
                log.warn("模型并发已满，跳过流式调用 modelCode={}", model.getCode());
                countSkipped(model, "concurrency_limit");
                lastError = new BusinessException(503, "模型并发已满: " + model.getCode());
                continue;
            }
            long start = System.currentTimeMillis();
            try {
                LlmProvider provider = providers.get(model.getProvider());
                if (provider == null) {
                    throw new BusinessException(500, "不支持的LLM provider: " + model.getProvider());
                }
                LlmResult result = provider.streamChat(model, messages, delta -> {
                    emitted[0] = true;
                    if (onDelta != null) {
                        onDelta.accept(delta);
                    }
                });
                long elapsed = System.currentTimeMillis() - start;
                circuitBreaker.onSuccess(model.getCode());
                recordCall(model, scene, true, elapsed, null, result);
                updateAvgResponse(model, elapsed);
                recordMetrics(model, true, elapsed);
                return result;
            } catch (Exception e) {
                long elapsed = System.currentTimeMillis() - start;
                circuitBreaker.onFailure(model.getCode());
                recordCall(model, scene, false, elapsed, e.getMessage(), null);
                recordMetrics(model, false, elapsed);
                log.warn("流式模型调用失败 modelCode={} provider={}: {}", model.getCode(), model.getProvider(), e.getMessage());
                lastError = new BusinessException(500, "流式模型调用失败[" + model.getCode() + "]: " + e.getMessage());
                if (emitted[0]) {
                    break;
                }
            } finally {
                semaphore.release();
            }
        }
        throw lastError != null ? lastError : new BusinessException(500, "LLM模型未配置或未启用: " + modelCode);
    }

    private void recordMetrics(SysLlmModel model, boolean success, long elapsed) {
        try {
            String provider = providerTag(model);
            meterRegistry.counter("marketgen.llm.requests",
                            "provider", provider, "model", model.getCode(),
                            "status", success ? "success" : "failure")
                    .increment();
            meterRegistry.timer("marketgen.llm.latency", "provider", provider, "model", model.getCode())
                    .record(elapsed, TimeUnit.MILLISECONDS);
            if (success && model.getPointsCost() != null && model.getPointsCost() > 0) {
                meterRegistry.counter("marketgen.llm.points",
                                "provider", provider, "model", model.getCode())
                        .increment(model.getPointsCost());
            }
        } catch (Exception e) {
            log.debug("记录模型指标失败: {}", e.getMessage());
        }
    }

    private void countSkipped(SysLlmModel model, String reason) {
        try {
            meterRegistry.counter("marketgen.llm.skipped",
                            "provider", providerTag(model), "model", model.getCode(), "reason", reason)
                    .increment();
        } catch (Exception e) {
            log.debug("记录模型跳过指标失败: {}", e.getMessage());
        }
    }

    private String providerTag(SysLlmModel model) {
        return model.getProvider() == null ? "unknown" : model.getProvider();
    }

    private LlmProvider requireProvider(SysLlmModel model) {
        LlmProvider provider = providers.get(model.getProvider());
        if (provider == null) {
            throw new BusinessException(500, "不支持的LLM provider: " + model.getProvider());
        }
        return provider;
    }

    private LlmResult invokeWithTimeout(SysLlmModel model, Supplier<LlmResult> call, boolean enforceMinTimeout) {
        int timeoutMs = model.getTimeoutMs() != null && model.getTimeoutMs() > 0
                ? model.getTimeoutMs() : DEFAULT_TIMEOUT_MS;
        if (enforceMinTimeout) {
            timeoutMs = (int) Math.max(timeoutMs, minCallTimeoutMs);
        }
        Future<LlmResult> future = callExecutor.submit(call::get);
        try {
            return future.get(timeoutMs, TimeUnit.MILLISECONDS);
        } catch (java.util.concurrent.TimeoutException e) {
            future.cancel(true);
            throw new BusinessException(504, "模型调用超时(" + timeoutMs + "ms)");
        } catch (InterruptedException e) {
            future.cancel(true);
            Thread.currentThread().interrupt();
            throw new BusinessException(500, "模型调用被中断");
        } catch (java.util.concurrent.ExecutionException e) {
            Throwable cause = e.getCause();
            throw new BusinessException(500, cause != null ? cause.getMessage() : e.getMessage());
        }
    }

    private int limitOf(SysLlmModel model) {
        return model.getConcurrentLimit() != null && model.getConcurrentLimit() > 0
                ? model.getConcurrentLimit() : DEFAULT_CONCURRENT_LIMIT;
    }

    /**
     * 主模型 -> fallback 链，最多 3 层，去重且仅保留已启用模型。
     * <p>allowFallback=false 时只返回单个模型（用于探活，避免降级掩盖真实健康状况）；
     * allowFallback=true 时，若数据库未配置 fallback，会自动追加全局默认/备用模型兜底。</p>
     */
    private List<SysLlmModel> resolveChain(String modelCode, boolean allowFallback) {
        String code = StringUtils.hasText(modelCode) ? modelCode : defaultModelCode;
        List<SysLlmModel> chain = new ArrayList<>();
        Set<Long> visited = new LinkedHashSet<>();
        SysLlmModel current = getModelConfig(code);
        int depth = 0;
        while (current != null && depth < MAX_CHAIN_DEPTH) {
            if (!visited.add(current.getId())) {
                break;
            }
            chain.add(current);
            if (!allowFallback) {
                break;
            }
            boolean autoFallback = Integer.valueOf(1).equals(current.getAutoFallback());
            if (!autoFallback || current.getFallbackModelId() == null) {
                break;
            }
            SysLlmModel fallback = getModelById(current.getFallbackModelId());
            if (fallback == null || !Integer.valueOf(1).equals(fallback.getEnabled())) {
                log.warn("fallback 模型不存在或未启用, modelCode={}, fallbackModelId={}",
                        current.getCode(), current.getFallbackModelId());
                break;
            }
            current = fallback;
            depth++;
        }
        if (allowFallback && chain.size() < MAX_CHAIN_DEPTH) {
            // 数据库未配置 fallback 时，按“默认模型 <-> 备用模型”自动组成兜底链
            String autoFallbackCode = code.equals(defaultModelCode) ? fallbackModelCode : defaultModelCode;
            appendIfAvailable(chain, visited, autoFallbackCode);
        }
        return chain;
    }

    private void appendIfAvailable(List<SysLlmModel> chain, Set<Long> visited, String code) {
        if (!StringUtils.hasText(code) || chain.size() >= MAX_CHAIN_DEPTH) {
            return;
        }
        SysLlmModel model = findEnabledModel(code);
        if (model == null) {
            log.warn("自动降级模型不存在或未启用, modelCode={}", code);
            return;
        }
        if (visited.contains(model.getId())) {
            return;
        }
        visited.add(model.getId());
        chain.add(model);
    }

    private SysLlmModel getModelConfig(String modelCode) {
        SysLlmModel model = findEnabledModel(modelCode);
        if (model == null) {
            throw new BusinessException(500, "LLM模型未配置或未启用: " + modelCode);
        }
        return model;
    }

    private SysLlmModel findEnabledModel(String modelCode) {
        CacheEntry entry = cache.get("code:" + modelCode);
        if (entry != null && System.currentTimeMillis() < entry.expireAt) {
            return entry.model;
        }
        SysLlmModel model = sysLlmModelMapper.selectOne(new LambdaQueryWrapper<SysLlmModel>()
                .eq(SysLlmModel::getCode, modelCode)
                .eq(SysLlmModel::getEnabled, 1)
                .last("LIMIT 1"));
        if (model != null) {
            cache.put("code:" + modelCode, new CacheEntry(model, System.currentTimeMillis() + CACHE_TTL_MS));
        }
        return model;
    }

    private SysLlmModel getModelById(Long id) {
        CacheEntry entry = cache.get("id:" + id);
        if (entry != null && System.currentTimeMillis() < entry.expireAt) {
            return entry.model;
        }
        SysLlmModel model = sysLlmModelMapper.selectById(id);
        if (model != null) {
            cache.put("id:" + id, new CacheEntry(model, System.currentTimeMillis() + CACHE_TTL_MS));
        }
        return model;
    }

    private void recordCall(SysLlmModel model, String scene, boolean success, long elapsed, String error, LlmResult result) {
        try {
            LlmCallLog callLog = new LlmCallLog();
            callLog.setModelCode(model.getCode());
            callLog.setProvider(model.getProvider());
            callLog.setModelName(model.getModelName());
            callLog.setScene(scene);
            callLog.setSuccess(success ? 1 : 0);
            callLog.setElapsedMs(elapsed);
            if (result != null) {
                if (result.promptTokens() > 0) {
                    callLog.setPromptTokens(result.promptTokens());
                }
                if (result.completionTokens() > 0) {
                    callLog.setCompletionTokens(result.completionTokens());
                }
                if (result.totalTokens() > 0) {
                    callLog.setTotalTokens(result.totalTokens());
                }
                LlmCost cost = llmCostService.compute(model, result.promptTokens(), result.completionTokens());
                if (cost != null) {
                    callLog.setCostAmount(cost.amount());
                    callLog.setCostCurrency(cost.currency());
                }
            }
            callLog.setErrorMsg(error == null ? null : (error.length() > 500 ? error.substring(0, 500) : error));
            callLog.setCreatedAt(LocalDateTime.now());
            llmCallLogMapper.insert(callLog);
        } catch (Exception e) {
            log.debug("写入模型调用日志失败: {}", e.getMessage());
        }
    }

    private void updateAvgResponse(SysLlmModel model, long elapsed) {
        try {
            llmCallLogMapper.updateAvgResponse(model.getId(), elapsed);
        } catch (Exception e) {
            log.debug("更新模型平均响应时间失败: {}", e.getMessage());
        }
    }

    public void evictAll() {
        cache.clear();
    }

    @PreDestroy
    public void shutdown() {
        callExecutor.shutdownNow();
    }

    private static class CacheEntry {
        final SysLlmModel model;
        final long expireAt;

        CacheEntry(SysLlmModel model, long expireAt) {
            this.model = model;
            this.expireAt = expireAt;
        }
    }
}
