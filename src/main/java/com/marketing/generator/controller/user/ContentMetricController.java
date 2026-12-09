package com.marketing.generator.controller.user;

import com.marketing.generator.common.Result;
import com.marketing.generator.common.SecurityUtil;
import com.marketing.generator.dto.ContentMetricDashboardVO;
import com.marketing.generator.dto.ContentMetricImportResultVO;
import com.marketing.generator.dto.PublishHourSuggestionVO;
import com.marketing.generator.service.ContentMetricService;
import com.marketing.generator.service.ContentMetricSyncService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * C 端内容效果数据：CSV 导入与看板。
 */
@Tag(name = "内容效果")
@SecurityRequirement(name = "Bearer JWT")
@RestController
@RequestMapping("/api/user/content-metrics")
public class ContentMetricController {

    private final ContentMetricService contentMetricService;
    private final ContentMetricSyncService contentMetricSyncService;

    public ContentMetricController(ContentMetricService contentMetricService,
                                   ContentMetricSyncService contentMetricSyncService) {
        this.contentMetricService = contentMetricService;
        this.contentMetricSyncService = contentMetricSyncService;
    }

    @Operation(summary = "导入效果数据", description = "CSV 表头需包含 metric_date 与 post_id/post_url，可选 impressions/likes/comments/shares/clicks/conversions/spend/revenue")
    @PostMapping("/import")
    public Result<ContentMetricImportResultVO> importCsv(@RequestPart("file") MultipartFile file) {
        return Result.success(contentMetricService.importCsv(file, SecurityUtil.currentUserId()));
    }

    @Operation(summary = "内容效果看板", description = "按日期/平台/模板/品牌聚合曝光、互动、转化与 ROI")
    @GetMapping("/dashboard")
    public Result<ContentMetricDashboardVO> dashboard(
            @Parameter(description = "开始日期 yyyy-MM-dd") @RequestParam(required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate startDate,
            @Parameter(description = "结束日期 yyyy-MM-dd") @RequestParam(required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate endDate,
            @Parameter(description = "平台筛选") @RequestParam(required = false) String platform) {
        return Result.success(contentMetricService.dashboard(SecurityUtil.currentUserId(), startDate, endDate, platform));
    }

    @Operation(summary = "手动同步效果数据", description = "立即拉取当前用户已发布作品的平台指标")
    @PostMapping("/sync")
    public Result<Map<String, Object>> sync() {
        int synced = contentMetricSyncService.syncOnce(SecurityUtil.currentUserId());
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("synced", synced);
        result.put("syncedAt", LocalDateTime.now());
        return Result.success(result);
    }

    @Operation(summary = "A11 最佳发布时间建议", description = "基于小时粒度指标按加权得分排序；无数据时返回空列表")
    @GetMapping("/best-publish-hours")
    public Result<java.util.List<PublishHourSuggestionVO>> bestPublishHours(
            @Parameter(description = "统计最近天数，默认30") @RequestParam(required = false) Integer days) {
        return Result.success(contentMetricService.bestPublishHours(SecurityUtil.currentUserId(), days));
    }

    @Operation(summary = "按发布记录查询指标", description = "按 publish_record_id 聚合曝光/互动/转化/花费/收入与 ROI，仅返回当前用户数据，最多 50 条")
    @GetMapping("/by-publish-records")
    public Result<List<Map<String, Object>>> byPublishRecords(
            @Parameter(description = "发布记录ID，逗号分隔，如 1,2") @RequestParam List<Long> ids) {
        return Result.success(contentMetricService.metricsByPublishRecords(
                SecurityUtil.currentUserId(), ids));
    }
}
