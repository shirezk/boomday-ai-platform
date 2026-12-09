package com.marketing.generator.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import lombok.Data;

@Data
@Schema(description = "A9 MFA 验证码请求")
public class MfaCodeRequest {

    @NotBlank(message = "验证码不能为空")
    @Schema(description = "6位TOTP验证码")
    private String code;
}
