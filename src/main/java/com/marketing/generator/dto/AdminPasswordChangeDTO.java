package com.marketing.generator.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
@Schema(description = "管理员修改密码请求")
public class AdminPasswordChangeDTO {

    @Schema(description = "原密码")
    @NotBlank(message = "请输入原密码")
    private String oldPassword;

    @Schema(description = "新密码(8-32位)")
    @NotBlank(message = "请输入新密码")
    @Size(min = 8, max = 32, message = "新密码长度需为 8-32 位")
    private String newPassword;
}
