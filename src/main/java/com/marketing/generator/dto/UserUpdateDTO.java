package com.marketing.generator.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

@Data
@Schema(description = "C端用户更新请求")
public class UserUpdateDTO {

    @Schema(description = "昵称", example = "测试用户")
    private String nickname;

    @Schema(description = "邮箱", example = "test@example.com")
    private String email;

    @Schema(description = "状态: 1启用 0禁用", example = "1")
    private Integer status;

    @Schema(description = "登录密码(为空则不修改)", example = "newpass123")
    private String password;

    @Schema(description = "体验模式是否不限次: 0限制 1不限", example = "1")
    private Integer experienceUnlimited;
}
