package com.marketing.generator.dto.publish;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 发布流视图对象（含各平台记录）
 */
@Data
@Schema(description = "发布流视图")
public class PublishFlowVO {

    @Schema(description = "发布流ID", example = "1001")
    private Long id;

    @Schema(description = "发布标题")
    private String title;

    @Schema(description = "发布正文")
    private String body;

    @Schema(description = "媒体文件列表")
    private List<String> mediaUrls;

    @Schema(description = "目标平台列表")
    private List<String> platforms;

    @Schema(description = "定时发布时间")
    private LocalDateTime scheduledAt;

    @Schema(description = "状态: pending/publishing/completed/partial_success/failed")
    private String status;

    @Schema(description = "审核状态: pending/passed/rejected")
    private String auditStatus;

    @Schema(description = "关联生成任务ID")
    private Long genTaskId;

    @Schema(description = "关联模板ID")
    private Long templateId;

    @Schema(description = "关联品牌ID")
    private Long brandId;

    @Schema(description = "已尝试次数")
    private Integer attemptCount;

    @Schema(description = "最近一次错误")
    private String lastError;

    @Schema(description = "创建时间")
    private LocalDateTime createdAt;

    @Schema(description = "各平台发布记录")
    private List<PublishRecordVO> records;

    /**
     * 单平台发布记录视图。
     */
    @Data
    @Schema(description = "单平台发布记录")
    public static class PublishRecordVO {

        @Schema(description = "记录ID")
        private Long id;

        @Schema(description = "平台")
        private String platform;

        @Schema(description = "状态: pending/success/failed")
        private String status;

        @Schema(description = "发布后的帖子URL")
        private String postUrl;

        @Schema(description = "帖子ID")
        private String postId;

        @Schema(description = "错误信息")
        private String error;
    }
}
