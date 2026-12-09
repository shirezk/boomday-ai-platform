package com.marketing.generator.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.util.ArrayList;
import java.util.List;

@Data
@Schema(description = "代码审查结果")
public class CodeReviewResultVO {

    @Schema(description = "代码评分(0-100)")
    private Integer score;

    @Schema(description = "审查总结")
    private String summary;

    @Schema(description = "问题列表")
    private List<Issue> issues = new ArrayList<>();

    @Schema(description = "消耗积分")
    private Integer pointsCost;

    @Data
    @Schema(description = "代码问题")
    public static class Issue {

        @Schema(description = "问题类型: bug/安全/性能/风格")
        private String type;

        @Schema(description = "严重程度: high/medium/low")
        private String severity;

        @Schema(description = "问题位置(如行号或函数名)")
        private String location;

        @Schema(description = "问题描述")
        private String description;

        @Schema(description = "修复建议")
        private String suggestion;

        @Schema(description = "证据（行号或代码片段）")
        private String evidence;
    }
}
