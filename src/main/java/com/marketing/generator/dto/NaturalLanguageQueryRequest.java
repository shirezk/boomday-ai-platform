package com.marketing.generator.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Data
@Schema(description = "自然语言查询请求")
public class NaturalLanguageQueryRequest {

    @NotNull(message = "数据源ID不能为空")
    @Schema(description = "数据源ID")
    private Long dataSourceId;

    @NotBlank(message = "自然语言问题不能为空")
    @Schema(description = "自然语言问题")
    private String naturalLanguage;

    @Schema(description = "查询名称(可选)")
    private String name;

    @Schema(description = "是否保存为报表")
    private Boolean saveReport;
}
