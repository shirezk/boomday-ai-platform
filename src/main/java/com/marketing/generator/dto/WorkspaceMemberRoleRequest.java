package com.marketing.generator.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import lombok.Data;

@Data
@Schema(description = "B5 修改成员角色")
public class WorkspaceMemberRoleRequest {

    @NotBlank(message = "角色不能为空")
    @Schema(description = "角色: admin/member", example = "admin")
    private String role;
}
