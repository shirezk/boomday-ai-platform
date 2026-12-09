package com.marketing.generator.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.AllArgsConstructor;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Schema(description = "表字段元数据")
public class ColumnMetaVO {

    @Schema(description = "字段名")
    private String name;

    @Schema(description = "字段类型")
    private String type;

    @Schema(description = "字段注释")
    private String comment;
}
