package com.marketing.generator.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import lombok.Data;

@Data
@Schema(description = "权限点新增/更新请求")
public class PermissionUpsertDTO {

    @Schema(description = "权限编码", example = "xhs_text", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotBlank(message = "权限编码不能为空")
    private String code;

    @Schema(description = "权限名称", example = "小红书图文", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotBlank(message = "权限名称不能为空")
    private String name;

    @Schema(description = "权限描述")
    private String description;

    @Schema(description = "所属平台", example = "用户端")
    private String platform;
}
