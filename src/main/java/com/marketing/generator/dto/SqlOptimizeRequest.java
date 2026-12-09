package com.marketing.generator.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import lombok.Data;

@Data
@Schema(description = "SQL优化请求")
public class SqlOptimizeRequest {

    @NotBlank(message = "SQL不能为空")
    @Schema(description = "需要优化的SQL语句")
    private String sql;

    @Schema(description = "数据库类型：mysql/postgresql/oracle/sqlserver", defaultValue = "mysql")
    private String dbType = "mysql";

    @Schema(description = "表结构信息（可选，用于更精准的优化）")
    private String tableSchema;
}