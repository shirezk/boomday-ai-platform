package com.marketing.generator.dto.promotion;

import com.marketing.generator.entity.PromotionTask;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
@Schema(description = "推广任务视图")
public class PromotionTaskVO {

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

    @Schema(description = "剩余名额")
    private int remainingSlots;

    @Schema(description = "创建者昵称")
    private String creatorName;

    @Schema(description = "创建时间")
    private LocalDateTime createdAt;

    @Schema(description = "更新时间")
    private LocalDateTime updatedAt;

    public static PromotionTaskVO from(PromotionTask entity) {
        if (entity == null) {
            return null;
        }
        PromotionTaskVO vo = new PromotionTaskVO();
        vo.setId(entity.getId());
        vo.setTitle(entity.getTitle());
        vo.setDescription(entity.getDescription());
        vo.setPlatform(entity.getPlatform());
        vo.setSettlementType(entity.getSettlementType());
        vo.setPricePerUnit(entity.getPricePerUnit());
        vo.setTotalBudget(entity.getTotalBudget());
        vo.setFrozenPoints(entity.getFrozenPoints());
        vo.setSettledPoints(entity.getSettledPoints());
        vo.setMaxPerUser(entity.getMaxPerUser());
        vo.setFanLimitMin(entity.getFanLimitMin());
        vo.setFanLimitMax(entity.getFanLimitMax());
        vo.setDeadline(entity.getDeadline());
        vo.setStatus(entity.getStatus());
        vo.setCreatorId(entity.getCreatorId());
        vo.setAcceptedCount(entity.getAcceptedCount());
        vo.setTotalSlots(entity.getTotalSlots());
        int total = entity.getTotalSlots() == null ? 0 : entity.getTotalSlots();
        int accepted = entity.getAcceptedCount() == null ? 0 : entity.getAcceptedCount();
        vo.setRemainingSlots(Math.max(0, total - accepted));
        vo.setCreatedAt(entity.getCreatedAt());
        vo.setUpdatedAt(entity.getUpdatedAt());
        return vo;
    }
}
