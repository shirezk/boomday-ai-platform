package com.marketing.generator.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

@Data
@Schema(description = "代码任务结果")
public class CodeTaskResultVO {

    @Schema(description = "生成的代码(或优化/添加注释后的代码)")
    private String code;

    @Schema(description = "代码解释说明")
    private String explanation;

    @Schema(description = "优化建议说明")
    private String suggestions;

    @Schema(description = "消耗积分")
    private Integer pointsCost;

    @Schema(description = "语言版本与框架")
    private String languageVersion;

    @Schema(description = "可运行入口")
    private String entryPoint;

    @Schema(description = "依赖清单")
    private String dependencies;
}
