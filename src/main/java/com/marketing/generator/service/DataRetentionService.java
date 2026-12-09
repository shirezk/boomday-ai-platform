package com.marketing.generator.service;

/**
 * B14 数据保留与清理：按可配置保留天数清理会持续增长的明细数据。
 */
public interface DataRetentionService {

    /**
     * 执行一次全量清理，返回删除的总记录数。
     */
    long run();
}
