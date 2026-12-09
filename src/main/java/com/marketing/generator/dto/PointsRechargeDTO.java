package com.marketing.generator.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Min;
import lombok.Data;

@Data
@Schema(description = "积分充值请求")
public class PointsRechargeDTO {

    @Schema(description = "充值金额", example = "100", requiredMode = Schema.RequiredMode.REQUIRED)
    @Min(value = 1, message = "充值金额必须大于0")
    private Integer amount;

    @Schema(description = "备注", example = "管理员手动充值")
    private String remark;

    @Schema(description = "管理员 Google 验证码（已绑定 TOTP 时必填）")
    private String totpCode;
}
