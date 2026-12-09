package com.marketing.generator.service.impl;

import com.marketing.generator.mapper.ContentMetricDailyMapper;
import com.marketing.generator.mapper.LlmCallLogMapper;
import com.marketing.generator.mapper.UsageDailyMapper;
import com.marketing.generator.service.DataRetentionService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * B14 实现：分页批量删除，避免长事务；每张表单次循环有上限，剩余留给下一次调度。
 */
@Service
public class DataRetentionServiceImpl implements DataRetentionService {

    private static final Logger log = LoggerFactory.getLogger(DataRetentionServiceImpl.class);

    private final LlmCallLogMapper llmCallLogMapper;
    private final UsageDailyMapper usageDailyMapper;
    private final ContentMetricDailyMapper contentMetricDailyMapper;

    @Value("${app.retention.llm-call-log-days:90}")
    private int llmCallLogDays;

    @Value("${app.retention.usage-daily-days:365}")
    private int usageDailyDays;

    @Value("${app.retention.content-metric-days:365}")
    private int contentMetricDays;

    @Value("${app.retention.batch-size:500}")
    private int batchSize;

    @Value("${app.retention.max-iterations:1000}")
    private int maxIterations;

    public DataRetentionServiceImpl(LlmCallLogMapper llmCallLogMapper,
                                    UsageDailyMapper usageDailyMapper,
                                    ContentMetricDailyMapper contentMetricDailyMapper) {
        this.llmCallLogMapper = llmCallLogMapper;
        this.usageDailyMapper = usageDailyMapper;
        this.contentMetricDailyMapper = contentMetricDailyMapper;
    }

    @Override
    public long run() {
        LocalDateTime now = LocalDateTime.now();
        long llm = cleanupLlmCallLog(now);
        long usage = cleanupUsageDaily(now.toLocalDate());
        long metric = cleanupContentMetrics(now.toLocalDate());
        long total = llm + usage + metric;
        if (total > 0) {
            log.info("[数据保留清理] 本轮删除 llm_call_log={}, usage_daily={}, content_metric_daily={}, 合计={}",
                    llm, usage, metric, total);
        }
        return total;
    }

    /**
     * 清理调用日志，返回删除条数。
     */
    public long cleanupLlmCallLog(LocalDateTime now) {
        LocalDateTime cutoff = now.minusDays(llmCallLogDays);
        return loopDelete("llm_call_log", batch -> llmCallLogMapper.deleteOlderThan(cutoff, batch));
    }

    /**
     * 清理用量日表，返回删除条数。
     */
    public long cleanupUsageDaily(LocalDate today) {
        LocalDate cutoff = today.minusDays(usageDailyDays);
        return loopDelete("usage_daily", batch -> usageDailyMapper.deleteOlderThan(cutoff, batch));
    }

    /**
     * 清理内容效果日指标，返回删除条数。
     */
    public long cleanupContentMetrics(LocalDate today) {
        LocalDate cutoff = today.minusDays(contentMetricDays);
        return loopDelete("content_metric_daily", batch -> contentMetricDailyMapper.deleteOlderThan(cutoff, batch));
    }

    private long loopDelete(String table, java.util.function.IntUnaryOperator deletion) {
        long total = 0;
        int iterations = 0;
        while (iterations < maxIterations) {
            int deleted = deletion.applyAsInt(batchSize);
            total += deleted;
            iterations++;
            if (deleted < batchSize) {
                break;
            }
        }
        if (iterations >= maxIterations) {
            log.warn("[数据保留清理] 表 {} 达到单轮迭代上限 {}，剩余数据留待下次调度", table, maxIterations);
        }
        return total;
    }
}
