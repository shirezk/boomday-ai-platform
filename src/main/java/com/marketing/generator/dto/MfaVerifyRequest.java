package com.marketing.generator.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import lombok.Data;

@Data
@Schema(description = "A9 MFA 登录验证")
public class MfaVerifyRequest {

    @NotBlank(message = "mfaToken不能为空")
    @Schema(description = "登录时返回的MFA临时令牌")
    private String mfaToken;

    @NotBlank(message = "验证码不能为空")
    @Schema(description = "6位TOTP验证码")
    private String code;
}
