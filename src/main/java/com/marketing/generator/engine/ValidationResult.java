package com.marketing.generator.engine;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.AllArgsConstructor;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Schema(description = "SQL校验结果")
public class ValidationResult {

    @Schema(description = "是否通过校验")
    private boolean passed;

    @Schema(description = "拒绝原因")
    private String reason;

    @Schema(description = "安全处理后的SQL")
    private String safeSql;

    public static ValidationResult fail(String reason) {
        return new ValidationResult(false, reason, null);
    }

    public static ValidationResult pass(String safeSql) {
        return new ValidationResult(true, null, safeSql);
    }
}
