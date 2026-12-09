package com.marketing.generator.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import lombok.Data;

@Data
@Schema(description = "SQL安全审计请求")
public class SqlSecurityRequest {

    @NotBlank(message = "SQL不能为空")
    @Schema(description = "需要审计的SQL语句")
    private String sql;

    @Schema(description = "数据库类型：mysql/postgresql/oracle/sqlserver", defaultValue = "mysql")
    private String dbType = "mysql";

    @Schema(description = "是否包含敏感表名（用逗号分隔，可选）")
    private String sensitiveTables;

    @Schema(description = "是否包含敏感字段名（用逗号分隔，可选）")
    private String sensitiveColumns;
}