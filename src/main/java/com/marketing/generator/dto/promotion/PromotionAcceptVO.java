package com.marketing.generator.dto.promotion;

import com.marketing.generator.entity.PromotionAccept;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
@Schema(description = "任务接取记录视图")
public class PromotionAcceptVO {

    @Schema(description = "主键")
    private Long id;

    @Schema(description = "任务ID")
    private Long taskId;

    @Schema(description = "接取者用户ID")
    private Long userId;

    @Schema(description = "发布内容URL")
    private String contentUrl;

    @Schema(description = "互动量")
    private Integer engagementCount;

    @Schema(description = "状态: pending/submitted/approved/rejected/settled")
    private String status;

    @Schema(description = "收益")
    private BigDecimal earnings;

    @Schema(description = "驳回原因")
    private String rejectReason;

    @Schema(description = "结算时间")
    private LocalDateTime settledAt;

    @Schema(description = "接取人昵称")
    private String userName;

    @Schema(description = "任务标题")
    private String taskTitle;

    @Schema(description = "平台")
    private String platform;

    @Schema(description = "结算类型")
    private String settlementType;

    @Schema(description = "单价")
    private BigDecimal pricePerUnit;

    @Schema(description = "创建时间")
    private LocalDateTime createdAt;

    @Schema(description = "更新时间")
    private LocalDateTime updatedAt;

    public static PromotionAcceptVO from(PromotionAccept entity) {
        if (entity == null) {
            return null;
        }
        PromotionAcceptVO vo = new PromotionAcceptVO();
        vo.setId(entity.getId());
        vo.setTaskId(entity.getTaskId());
        vo.setUserId(entity.getUserId());
        vo.setContentUrl(entity.getContentUrl());
        vo.setEngagementCount(entity.getEngagementCount());
        vo.setStatus(entity.getStatus());
        vo.setEarnings(entity.getEarnings());
        vo.setRejectReason(entity.getRejectReason());
        vo.setSettledAt(entity.getSettledAt());
        vo.setCreatedAt(entity.getCreatedAt());
        vo.setUpdatedAt(entity.getUpdatedAt());
        return vo;
    }
}
