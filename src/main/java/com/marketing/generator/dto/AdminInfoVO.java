package com.marketing.generator.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

@Data
@Schema(description = "管理员信息")
public class AdminInfoVO {

    @Schema(description = "主键ID", example = "1")
    private Long id;

    @Schema(description = "用户名", example = "admin")
    private String username;

    @Schema(description = "昵称", example = "管理员")
    private String nickname;

    @Schema(description = "状态: 1启用 0禁用", example = "1")
    private Integer status;

    @Schema(description = "权限编码列表")
    private java.util.List<String> permissions;
}
