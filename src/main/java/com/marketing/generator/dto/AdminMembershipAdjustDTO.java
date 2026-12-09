package com.marketing.generator.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@Schema(description = "管理员手动调整会员等级请求")
public class AdminMembershipAdjustDTO {

    @Schema(description = "目标用户ID", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotNull(message = "用户ID不能为空")
    private Long userId;

    @Schema(description = "目标等级(1=free / 2=pro / 3=enterprise)", requiredMode = Schema.RequiredMode.REQUIRED,
            example = "2")
    @NotNull(message = "目标等级不能为空")
    private Integer targetLevel;

    @Schema(description = "到期时间(可选, null 表示按默认周期计算或永久)")
    private LocalDateTime expireAt;

    @Schema(description = "管理员 Google 验证码（已绑定 TOTP 时必填）")
    private String totpCode;
}
