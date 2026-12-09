package com.marketing.generator.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import lombok.Data;

@Data
@Schema(description = "管理员解绑 TOTP 请求")
public class AdminTotpUnbindDTO {

    @Schema(description = "当前登录密码")
    @NotBlank(message = "请输入登录密码")
    private String password;

    @Schema(description = "当前 Google 验证码")
    @NotBlank(message = "请输入Google验证码")
    private String totpCode;
}
