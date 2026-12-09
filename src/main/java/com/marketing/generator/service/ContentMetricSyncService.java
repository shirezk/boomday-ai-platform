package com.marketing.generator.service;

/**
 * A2 平台指标自动回收（单平台试点）。
 * 从 AiToEarn 拉取已发布作品的指标，幂等 upsert 到 content_metric_daily。
 */
public interface ContentMetricSyncService {

    /**
     * 执行一次同步，返回成功写入的记录数。单条失败不中断批次。
     */
    int syncOnce();

    /**
     * 只同步指定用户的发布记录，供 C 端“同步我的数据”使用。
     */
    int syncOnce(Long userId);
}
