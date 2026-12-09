package com.marketing.generator.dto.promotion;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
@Schema(description = "创建推广任务请求")
public class CreatePromotionTaskDTO {

    @Schema(description = "任务标题", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotBlank(message = "title不能为空")
    private String title;

    @Schema(description = "任务描述")
    private String description;

    @Schema(description = "目标平台", requiredMode = Schema.RequiredMode.REQUIRED, example = "douyin")
    @NotBlank(message = "platform不能为空")
    private String platform;

    @Schema(description = "结算类型: CPS/CPE/CPM", requiredMode = Schema.RequiredMode.REQUIRED, example = "CPS")
    @NotBlank(message = "settlementType不能为空")
    private String settlementType;

    @Schema(description = "单价", requiredMode = Schema.RequiredMode.REQUIRED, example = "10.00")
    @NotNull(message = "pricePerUnit不能为空")
    @Positive(message = "pricePerUnit必须大于0")
    private BigDecimal pricePerUnit;

    @Schema(description = "总预算", requiredMode = Schema.RequiredMode.REQUIRED, example = "5000.00")
    @NotNull(message = "totalBudget不能为空")
    @Positive(message = "totalBudget必须大于0")
    private BigDecimal totalBudget;

    @Schema(description = "每人限接数", example = "1")
    @NotNull(message = "maxPerUser不能为空")
    private Integer maxPerUser;

    @Schema(description = "粉丝数下限(可选)", example = "1000")
    private Integer fanLimitMin;

    @Schema(description = "粉丝数上限(可选)", example = "100000")
    private Integer fanLimitMax;

    @Schema(description = "截止日期", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotNull(message = "deadline不能为空")
    private LocalDateTime deadline;

    @Schema(description = "总名额", requiredMode = Schema.RequiredMode.REQUIRED, example = "50")
    @NotNull(message = "totalSlots不能为空")
    @Positive(message = "totalSlots必须大于0")
    private Integer totalSlots;
}
