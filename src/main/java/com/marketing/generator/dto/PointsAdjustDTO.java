package com.marketing.generator.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Data
@Schema(description = "管理员手动调整积分")
public class PointsAdjustDTO {

    @Schema(description = "用户ID", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotNull(message = "用户ID不能为空")
    private Long userId;

    @Schema(description = "调整金额(正=增加,负=扣减)", requiredMode = Schema.RequiredMode.REQUIRED, example = "100")
    @NotNull(message = "调整金额不能为空")
    private Integer amount;

    @Schema(description = "备注", example = "活动赠送")
    private String remark;

    @Schema(description = "管理员 Google 验证码（已绑定 TOTP 时必填）")
    private String totpCode;
}
