package com.marketing.generator.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

@Data
@Schema(description = "C端用户修改密码请求")
public class ChangePasswordDTO {

    @Schema(description = "原密码")
    private String oldPassword;

    @Schema(description = "新密码(8-32位)")
    private String newPassword;
}
