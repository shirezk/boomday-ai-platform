package com.marketing.generator.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

@Data
@Schema(description = "权限信息")
public class PermissionVO {

    @Schema(description = "主键ID", example = "1")
    private Long id;

    @Schema(description = "权限编码", example = "weibo_text")
    private String code;

    @Schema(description = "权限名称", example = "微博图文")
    private String name;

    @Schema(description = "权限描述", example = "微博平台图文内容生成")
    private String description;

    @Schema(description = "所属平台", example = "微博")
    private String platform;
}
