package com.marketing.generator.service;

import com.marketing.generator.dto.ContentMetricDashboardVO;
import com.marketing.generator.dto.ContentMetricImportResultVO;
import com.marketing.generator.dto.PublishHourSuggestionVO;
import org.springframework.web.multipart.MultipartFile;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

/**
 * 内容效果数据服务：CSV 导入与看板聚合。
 */
public interface ContentMetricService {

    /**
     * 导入平台效果 CSV。按 post_id / post_url 关联到当前用户的发布记录，幂等 upsert。
     */
    ContentMetricImportResultVO importCsv(MultipartFile file, Long userId);

    /**
     * 按日期/平台/模板/品牌聚合看板。
     */
    ContentMetricDashboardVO dashboard(Long userId, LocalDate startDate, LocalDate endDate, String platform);

    /**
     * A11 基于小时粒度指标给出最佳发布时间建议（按加权得分降序）。
     */
    List<PublishHourSuggestionVO> bestPublishHours(Long userId, Integer days);

    /**
     * 按发布记录聚合指标（impressions/likes/comments/shares/clicks/conversions/spend/revenue/roi）。
     * 仅返回当前用户的数据，单次最多 50 条发布记录。
     */
    List<Map<String, Object>> metricsByPublishRecords(Long userId, List<Long> ids);
}
