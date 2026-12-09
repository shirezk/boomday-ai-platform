package com.marketing.generator.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

@Data
@Schema(description = "邮件配置分页查询")
public class MailConfigPageQuery {

    @Schema(description = "页码", example = "1")
    private Long current = 1L;

    @Schema(description = "每页条数", example = "10")
    private Long size = 10L;

    @Schema(description = "邮箱服务商(可选,取值: 163/gmail/custom)", example = "163")
    private String provider;

    @Schema(description = "是否启用(可选): 1启用 0禁用", example = "1")
    private Integer enabled;
}
