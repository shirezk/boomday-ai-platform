package com.marketing.generator.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import lombok.Data;

import java.util.List;

@Data
@Schema(description = "Prompt A/B 实验配置")
public class PromptExperimentDTO {

    @NotBlank(message = "promptCode 不能为空")
    private String promptCode;

    @NotBlank(message = "实验名称不能为空")
    private String name;

    private String description;

    @Valid
    @NotEmpty(message = "至少配置一个变体")
    private List<VariantDTO> variants;

    @Data
    @Schema(description = "实验变体")
    public static class VariantDTO {
        @NotBlank(message = "变体标识不能为空")
        private String variantKey;
        @NotBlank(message = "变体内容不能为空")
        private String content;
        private Integer weight;
        private Boolean control;
    }
}
