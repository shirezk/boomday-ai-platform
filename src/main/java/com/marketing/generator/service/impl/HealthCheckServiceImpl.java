package com.marketing.generator.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.marketing.generator.common.BusinessException;
import com.marketing.generator.entity.SysLlmModel;
import com.marketing.generator.mapper.SysLlmModelMapper;
import com.marketing.generator.service.HealthCheckService;
import com.marketing.generator.service.LlmDispatchService;
import com.marketing.generator.service.LlmModelService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 模型健康检查服务实现
 * 对已启用的 LLM 模型发送探活请求, 更新 last_health_time 与 last_health_status 字段;
 * 连续失败且配置了 auto_fallback 时, 自动切换到 fallback_model_id
 */
@Service
public class HealthCheckServiceImpl implements HealthCheckService {

    private static final Logger log = LoggerFactory.getLogger(HealthCheckServiceImpl.class);

    private static final int FAILURE_THRESHOLD = 3;

    private final SysLlmModelMapper sysLlmModelMapper;
    private final LlmModelService llmModelService;
    private final LlmDispatchService llmDispatchService;

    /** 模型连续失败次数缓存: modelId -> 失败次数 */
    private final Map<Long, Integer> failureCounter = new ConcurrentHashMap<>();

    public HealthCheckServiceImpl(SysLlmModelMapper sysLlmModelMapper,
                                    LlmModelService llmModelService,
                                    LlmDispatchService llmDispatchService) {
        this.sysLlmModelMapper = sysLlmModelMapper;
        this.llmModelService = llmModelService;
        this.llmDispatchService = llmDispatchService;
    }

    @Override
    public List<Map<String, Object>> checkAllModels() {
        List<SysLlmModel> models = sysLlmModelMapper.selectList(new LambdaQueryWrapper<SysLlmModel>()
                .eq(SysLlmModel::getEnabled, 1));
        List<Map<String, Object>> results = new ArrayList<>();
        if (models.isEmpty()) {
            return results;
        }
        log.info("定时检查模型健康状态, 共{}个", models.size());
        for (SysLlmModel model : models) {
            try {
                results.add(checkModel(model.getId()));
            } catch (Exception e) {
                log.error("模型健康检查异常, modelCode={}", model.getCode(), e);
            }
        }
        return results;
    }

    @Override
    public Map<String, Object> checkModel(Long modelId) {
        SysLlmModel model = sysLlmModelMapper.selectById(modelId);
        if (model == null) {
            throw new BusinessException(404, "模型不存在");
        }

        long start = System.currentTimeMillis();
        boolean healthy;
        boolean probeSupported = "text".equals(model.getModelType());
        String errorMsg = null;
        try {
            if (probeSupported) {
                llmModelService.testModelConnectivity(model.getCode());
            }
            // 非文本模型(图片/视频/TTS等)暂无轻量级连通性测试, 不做健康判定
            healthy = true;
        } catch (Exception e) {
            healthy = false;
            errorMsg = e.getMessage();
            log.debug("模型连通测试失败, modelCode={}, error={}", model.getCode(), e.getMessage());
        }
        long elapsed = System.currentTimeMillis() - start;

        // 更新 last_health_status 与 last_health_time 字段
        LocalDateTime now = LocalDateTime.now();
        SysLlmModel update = new SysLlmModel();
        update.setId(modelId);
        update.setLastHealthStatus(healthy ? "healthy" : "unhealthy");
        update.setLastHealthTime(now);
        sysLlmModelMapper.updateById(update);

        // 处理自动降级逻辑(仅对支持探活且开启了 auto_fallback 的模型生效)
        if (probeSupported && Integer.valueOf(1).equals(model.getAutoFallback())) {
            handleAutoFallback(model, healthy);
        }

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("id", modelId);
        result.put("code", model.getCode());
        result.put("name", model.getName());
        result.put("healthy", healthy);
        result.put("probeSupported", probeSupported);
        result.put("responseMs", elapsed);
        result.put("errorMsg", errorMsg);
        result.put("lastHealthTime", now);
        result.put("lastHealthStatus", healthy ? "healthy" : "unhealthy");
        return result;
    }

    /**
     * 自动降级处理: 健康时清空计数, 连续失败达到阈值时切换到备用模型
     */
    private void handleAutoFallback(SysLlmModel model, boolean healthy) {
        if (healthy) {
            failureCounter.remove(model.getId());
            return;
        }
        int failures = failureCounter.merge(model.getId(), 1, Integer::sum);
        log.warn("模型健康检查失败, modelCode={}, 连续失败次数={}", model.getCode(), failures);
        if (failures >= FAILURE_THRESHOLD) {
            triggerFallback(model);
            failureCounter.remove(model.getId());
        }
    }

    /**
     * 触发降级：不改 enabled 配置，仅刷新调度缓存，由 fallback 链与熔断器在调用时接管。
     */
    private void triggerFallback(SysLlmModel model) {
        if (model.getFallbackModelId() == null) {
            log.warn("模型连续失败达到阈值但未配置 fallback_model_id, modelCode={}", model.getCode());
            return;
        }
        SysLlmModel fallback = sysLlmModelMapper.selectById(model.getFallbackModelId());
        if (fallback == null || !Integer.valueOf(1).equals(fallback.getEnabled())) {
            log.warn("备用模型不存在或未启用, modelCode={}, fallbackModelId={}",
                    model.getCode(), model.getFallbackModelId());
            return;
        }

        llmDispatchService.evictAll();

        log.warn("模型健康异常, 路由将优先使用备用模型: modelCode={} -> fallbackModelCode={}",
                model.getCode(), fallback.getCode());
    }
}
