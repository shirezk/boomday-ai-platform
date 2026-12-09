package com.marketing.generator.service.impl;

import com.marketing.generator.dto.PublishMetricCandidate;
import com.marketing.generator.dto.aitoearn.PublishResultVO;
import com.marketing.generator.entity.ContentMetricDaily;
import com.marketing.generator.integration.aitoearn.AitoEarnPublishService;
import com.marketing.generator.mapper.ContentMetricDailyMapper;
import com.marketing.generator.mapper.PublishRecordMapper;
import com.marketing.generator.service.ContentMetricSyncService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.UUID;

/**
 * A2 平台指标自动回收（全平台）。
 * <p>
 * 从 AiToEarn 拉取已发布作品指标，幂等 upsert 到 content_metric_daily（source=aitoearn_sync）。
 * 单条失败不中断批次；无指标字段的结果跳过，不写脏数据。
 */
@Slf4j
@Service
public class ContentMetricSyncServiceImpl implements ContentMetricSyncService {

    static final String SOURCE = "aitoearn_sync";

    private final PublishRecordMapper publishRecordMapper;
    private final ContentMetricDailyMapper metricMapper;
    private final AitoEarnPublishService aitoEarnPublishService;

    @Value("${app.aitoearn.metrics-sync.platforms:rednote,douyin,wechat_video,kuaishou,bilibili,wechat_mp,tiktok,youtube,facebook,instagram,threads,twitter,pinterest,linkedin}")
    private String platforms;
    @Value("${app.aitoearn.metrics-sync.batch-size:200}")
    private int batchSize;
    @Value("${app.aitoearn.metrics-sync.lookback-days:30}")
    private int lookbackDays;

    public ContentMetricSyncServiceImpl(PublishRecordMapper publishRecordMapper,
                                        ContentMetricDailyMapper metricMapper,
                                        AitoEarnPublishService aitoEarnPublishService) {
        this.publishRecordMapper = publishRecordMapper;
        this.metricMapper = metricMapper;
        this.aitoEarnPublishService = aitoEarnPublishService;
    }

    @Override
    public int syncOnce() {
        return syncOnce(null);
    }

    @Override
    public int syncOnce(Long userId) {
        List<String> plats = parsePlatforms();
        if (plats.isEmpty()) {
            return 0;
        }
        LocalDateTime since = LocalDateTime.now().minusDays(Math.max(1, lookbackDays));
        int limit = Math.max(1, batchSize);
        List<PublishMetricCandidate> candidates = publishRecordMapper
                .selectSyncCandidates(plats, since, limit, userId);
        if (candidates == null || candidates.isEmpty()) {
            return 0;
        }
        String batch = UUID.randomUUID().toString().replace("-", "");
        LocalDateTime syncedAt = LocalDateTime.now();
        int synced = 0;
        for (PublishMetricCandidate c : candidates) {
            try {
                PublishResultVO hit = pickPlatformResult(c);
                if (hit == null || !hasAnyMetric(hit)) {
                    continue;
                }
                ContentMetricDaily row = toRow(c, hit, batch, syncedAt);
                metricMapper.upsertDaily(row);
                synced++;
            } catch (Exception e) {
                log.warn("A2 指标同步失败 recordId={} flowId={}: {}", c.getRecordId(), c.getFlowId(), e.getMessage());
            }
        }
        log.info("A2 指标同步完成 batch={} candidates={} synced={}", batch, candidates.size(), synced);
        return synced;
    }

    private PublishResultVO pickPlatformResult(PublishMetricCandidate c) {
        List<PublishResultVO> results = aitoEarnPublishService.getFlowStatus(c.getFlowId(), c.getUserId());
        if (results == null || results.isEmpty()) {
            return null;
        }
        for (PublishResultVO r : results) {
            if (c.getPlatform() != null && c.getPlatform().equalsIgnoreCase(r.getPlatform())) {
                return r;
            }
        }
        // 无精确平台匹配时，兜底取首个带指标的结果
        for (PublishResultVO r : results) {
            if (hasAnyMetric(r)) {
                return r;
            }
        }
        return null;
    }

    private boolean hasAnyMetric(PublishResultVO r) {
        return r.getImpressions() != null || r.getLikes() != null || r.getComments() != null
                || r.getShares() != null || r.getClicks() != null || r.getConversions() != null
                || r.getSpend() != null || r.getRevenue() != null;
    }

    private ContentMetricDaily toRow(PublishMetricCandidate c, PublishResultVO r, String batch, LocalDateTime syncedAt) {
        ContentMetricDaily m = new ContentMetricDaily();
        m.setPublishRecordId(c.getRecordId());
        m.setFlowId(c.getFlowId());
        m.setWorkspaceId(c.getWorkspaceId());
        m.setPlatform(c.getPlatform());
        m.setMetricDate(LocalDate.now());
        m.setImpressions(r.getImpressions());
        m.setLikes(r.getLikes());
        m.setComments(r.getComments());
        m.setShares(r.getShares());
        m.setClicks(r.getClicks());
        m.setConversions(r.getConversions());
        m.setSpend(r.getSpend());
        m.setRevenue(r.getRevenue());
        m.setRawJson(r.getRawJson());
        m.setSource(SOURCE);
        m.setSyncBatch(batch);
        m.setSyncedAt(syncedAt);
        return m;
    }

    private List<String> parsePlatforms() {
        if (!StringUtils.hasText(platforms)) {
            return Collections.emptyList();
        }
        return Arrays.stream(platforms.split(","))
                .map(String::trim)
                .filter(StringUtils::hasText)
                .toList();
    }
}
