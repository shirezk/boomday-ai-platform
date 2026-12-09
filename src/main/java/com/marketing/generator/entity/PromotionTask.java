package com.marketing.generator.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
@TableName("promotion_task")
@Schema(description = "推广任务")
public class PromotionTask {

    @TableId(type = IdType.AUTO)
    @Schema(description = "主键")
    private Long id;

    @Schema(description = "任务标题")
    private String title;

    @Schema(description = "任务描述")
    private String description;

    @Schema(description = "目标平台")
    private String platform;

    @Schema(description = "结算类型: CPS/CPE/CPM")
    private String settlementType;

    @Schema(description = "单价")
    private BigDecimal pricePerUnit;

    @Schema(description = "总预算")
    private BigDecimal totalBudget;

    @Schema(description = "当前冻结积分")
    private Integer frozenPoints;

    @Schema(description = "已结算积分")
    private Integer settledPoints;

    @Schema(description = "每人限接数")
    private Integer maxPerUser;

    @Schema(description = "粉丝数下限")
    private Integer fanLimitMin;

    @Schema(description = "粉丝数上限")
    private Integer fanLimitMax;

    @Schema(description = "截止日期")
    private LocalDateTime deadline;

    @Schema(description = "状态: open/in_progress/completed/cancelled")
    private String status;

    @Schema(description = "创建者用户ID")
    private Long creatorId;

    @Schema(description = "已接取数")
    private Integer acceptedCount;

    @Schema(description = "总名额")
    private Integer totalSlots;

    @Schema(description = "创建时间")
    private LocalDateTime createdAt;

    @Schema(description = "更新时间")
    private LocalDateTime updatedAt;
}
