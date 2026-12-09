package com.marketing.generator.service;

import java.util.Map;

/**
 * B4 工作空间媒体存储配额：仅统计与告警，不阻断上传。
 */
public interface MediaQuotaService {

    /**
     * 查询工作空间用量：usedBytes/quotaBytes/percent。
     */
    Map<String, Object> usage(Long workspaceId, Long userId);

    /**
     * 超过配额时发出告警（24 小时冷却），不做拦截。
     */
    void warnIfExceeded(Long workspaceId);
}
