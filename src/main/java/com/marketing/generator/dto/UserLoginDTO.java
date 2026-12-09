package com.marketing.generator.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import lombok.Data;

@Data
@Schema(description = "用户登录请求")
public class UserLoginDTO {

    @Schema(description = "登录用户名或邮箱", example = "testuser 或 test@example.com", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotBlank(message = "用户名或邮箱不能为空")
    private String username;

    @Schema(description = "登录密码", example = "test123", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotBlank(message = "密码不能为空")
    private String password;

    @Schema(description = "A9 可选：已启用MFA的用户需传入6位TOTP验证码；未传时返回 mfaRequired=true")
    private String totpCode;
}
