package com.marketing.generator.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 多平台发布流。一次「一键发布」请求对应一条记录。
 */
@Data
@TableName("publish_flow")
@Schema(description = "发布流")
public class PublishFlow {

    @TableId(type = IdType.AUTO)
    @Schema(description = "主键")
    private Long id;

    @Schema(description = "用户ID")
    private Long userId;

    @Schema(description = "发布标题")
    private String title;

    @Schema(description = "发布正文")
    private String body;

    @Schema(description = "媒体URL列表(JSON字符串)")
    private String mediaUrls;

    @Schema(description = "目标平台列表JSON")
    private String platforms;

    @Schema(description = "定时发布时间(NULL为立即)")
    private LocalDateTime scheduledAt;

    @Schema(description = "状态: pending/publishing/completed/partial_success/failed")
    private String status;

    @Schema(description = "审核状态: pending/passed/rejected")
    private String auditStatus;

    @Schema(description = "审核记录ID")
    private Long auditRecordId;

    @Schema(description = "关联生成任务ID")
    private Long genTaskId;

    @Schema(description = "关联模板ID")
    private Long templateId;

    @Schema(description = "关联品牌ID")
    private Long brandId;

    @Schema(description = "所属工作空间ID")
    private Long workspaceId;

    @Schema(description = "AiToEarn 发布流ID")
    private Long remoteFlowId;

    @Schema(description = "执行租约持有者")
    private String lockedBy;

    @Schema(description = "执行租约到期时间")
    private LocalDateTime lockedUntil;

    @Schema(description = "已尝试次数")
    private Integer attemptCount;

    @Schema(description = "下次重试时间")
    private LocalDateTime nextRetryAt;

    @Schema(description = "最近一次错误")
    private String lastError;

    @Schema(description = "创建时间")
    private LocalDateTime createdAt;

    @Schema(description = "更新时间")
    private LocalDateTime updatedAt;
}
