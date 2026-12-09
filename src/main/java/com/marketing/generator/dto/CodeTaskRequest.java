package com.marketing.generator.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

@Data
@Schema(description = "AI代码助手请求")
public class CodeTaskRequest {

    @Schema(description = "自然语言描述(代码生成时使用)")
    private String description;

    @Schema(description = "编程语言: Python/Java/JavaScript/Go/Rust/C++/SQL/Shell")
    private String language;

    @Schema(description = "待处理的代码(解释/优化/添加注释/审查时使用)")
    private String code;

    @Schema(description = "操作类型: generate/explain/optimize/comment/review")
    private String operation;

    @Schema(description = "语言版本(可选，如 Java 17、Python 3.11)")
    private String languageVersion;

    @Schema(description = "框架/依赖(可选，如 Spring Boot 3、React 18)")
    private String framework;
}
