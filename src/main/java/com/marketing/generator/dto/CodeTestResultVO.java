package com.marketing.generator.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Schema(description = "代码测试用例生成结果")
public class CodeTestResultVO {

    @Schema(description = "原始代码")
    private String originalCode;

    @Schema(description = "测试框架：JUnit/Pytest/PyTest/GoTest/Jest/Mocha")
    private String testFramework;

    @Schema(description = "测试代码")
    private String testCode;

    @Schema(description = "测试用例列表")
    private List<TestCase> testCases;

    @Schema(description = "测试覆盖率预估")
    private String coverageEstimate;

    @Schema(description = "执行说明")
    private String executionNote;

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    @Schema(description = "测试用例")
    public static class TestCase {
        @Schema(description = "用例编号")
        private Integer id;

        @Schema(description = "用例名称")
        private String name;

        @Schema(description = "测试类型：normal/edge/corner/exception")
        private String type;

        @Schema(description = "输入描述")
        private String input;

        @Schema(description = "预期输出")
        private String expected;

        @Schema(description = "测试目的")
        private String purpose;
    }
}