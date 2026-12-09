package com.marketing.generator.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import lombok.Data;

import java.util.List;

@Data
@Schema(description = "表单字段 AI 帮写请求")
public class FieldAssistRequest {

    @Schema(description = "所属工作流名称", example = "小红书图文种草包")
    private String workflowName;

    @Schema(description = "字段名称", example = "核心卖点", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotBlank(message = "fieldLabel不能为空")
    private String fieldLabel;

    @Schema(description = "字段类型: text/textarea/select/radio", example = "textarea")
    private String fieldType;

    @Schema(description = "字段最大字数(可选)")
    private Integer maxLength;

    @Schema(description = "可选值(select/radio 字段)")
    private List<String> options;

    @Schema(description = "其他已填写的字段摘要")
    private String context;

    @Schema(description = "品牌(可选)")
    private String brand;

    @Schema(description = "品牌ID(可选)")
    private Long brandId;

    @Schema(description = "联网检索关键词(不传时使用品牌名，可用于品类检索)")
    private String searchQuery;

    @Schema(description = "是否联网检索品牌/品类信息", example = "true")
    private Boolean enableBrandSearch = true;

    @Schema(description = "目标平台", example = "小红书")
    private String platform;

    @Schema(description = "大模型编码(可选)")
    private String llmModel;
}
