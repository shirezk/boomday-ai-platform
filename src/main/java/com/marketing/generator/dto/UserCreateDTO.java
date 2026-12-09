package com.marketing.generator.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import lombok.Data;

@Data
@Schema(description = "C端用户创建请求")
public class UserCreateDTO {

    @Schema(description = "登录用户名", example = "testuser", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotBlank(message = "用户名不能为空")
    private String username;

    @Schema(description = "登录密码", example = "test123", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotBlank(message = "密码不能为空")
    private String password;

    @Schema(description = "昵称", example = "测试用户")
    private String nickname;

    @Schema(description = "邮箱", example = "test@example.com")
    private String email;

    @Schema(description = "状态: 1启用 0禁用", example = "1")
    private Integer status = 1;
}
