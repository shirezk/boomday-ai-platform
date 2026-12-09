package com.marketing.generator.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
@TableName("promotion_accept")
@Schema(description = "任务接取记录")
public class PromotionAccept {

    @TableId(type = IdType.AUTO)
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

    @Schema(description = "创建时间")
    private LocalDateTime createdAt;

    @Schema(description = "更新时间")
    private LocalDateTime updatedAt;
}
