package com.marketing.generator.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import lombok.Data;

@Data
@Schema(description = "TOTP绑定请求")
public class TotpBindDTO {

    @Schema(description = "MFA临时令牌(登录时返回，登录绑定场景必填)")
    private String mfaToken;

    @Schema(description = "TOTP密钥(setup接口返回，绑定时必填)")
    private String secret;

    @Schema(description = "Google验证码(绑定确认时必填)", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotBlank(message = "验证码不能为空")
    private String totpCode;
}
