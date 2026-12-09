package com.marketing.generator.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import lombok.Data;

@Data
@Schema(description = "TOTP验证请求(登录二次验证)")
public class TotpVerifyDTO {

    @Schema(description = "MFA临时令牌(登录时返回)", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotBlank(message = "MFA令牌不能为空")
    private String mfaToken;

    @Schema(description = "Google验证码", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotBlank(message = "验证码不能为空")
    private String totpCode;
}
