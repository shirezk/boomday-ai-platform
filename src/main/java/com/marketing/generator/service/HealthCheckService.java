package com.marketing.generator.service;

import java.util.List;
import java.util.Map;

/**
 * 模型健康检查服务
 * 对已启用的 LLM 模型发送探活请求, 更新 last_health_time 与 last_health_status 字段
 */
public interface HealthCheckService {

    /**
     * 遍历所有已启用的 LLM 模型进行探活
     *
     * @return 每个模型的检查结果列表
     */
    List<Map<String, Object>> checkAllModels();

    /**
     * 对单个模型发送探活请求, 更新 last_health_time 和 last_health_status 字段
     *
     * @param modelId 模型ID
     * @return 检查结果(包含 healthy / responseMs / errorMsg / lastHealthTime 等)
     */
    Map<String, Object> checkModel(Long modelId);
}
