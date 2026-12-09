package com.marketing.generator.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Data
@Schema(description = "会员升级请求")
public class MembershipUpgradeDTO {

    @Schema(description = "套餐ID(memberships.id)", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotNull(message = "套餐ID不能为空")
    private Long planId;

    @Schema(description = "订阅周期: monthly=月付 yearly=年付", requiredMode = Schema.RequiredMode.REQUIRED,
            example = "monthly")
    @NotNull(message = "订阅周期不能为空")
    private String period;
}
