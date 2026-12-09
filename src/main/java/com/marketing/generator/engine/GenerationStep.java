package com.marketing.generator.engine;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.util.ArrayList;
import java.util.List;

/**
 * 草稿生成步骤。借鉴 AiToEarn GenerationStep 设计, 描述单个生成动作及其依赖关系。
 */
@Data
@Schema(description = "生成步骤")
public class GenerationStep {

    /**
     * 步骤类型枚举。code 对标 AiToEarn 原始字符串。
     */
    public enum StepType {
        GENERATE_TITLE("generate-title", "生成标题"),
        GENERATE_BODY("generate-body", "生成正文"),
        GENERATE_TAGS("generate-tags", "生成标签"),
        GENERATE_IMAGE("generate-image", "生成图片"),
        GENERATE_VIDEO("generate-video", "生成视频"),
        GENERATE_DESCRIPTION("generate-description", "生成描述"),
        GENERATE_SCRIPT("generate-script", "生成脚本");

        private final String code;
        private final String description;

        StepType(String code, String description) {
            this.code = code;
            this.description = description;
        }

        public String getCode() {
            return code;
        }

        public String getDescription() {
            return description;
        }
    }

    @Schema(description = "步骤类型")
    private StepType type;

    @Schema(description = "依赖的步骤索引列表")
    private List<Integer> dependencies = new ArrayList<>();

    @Schema(description = "平台特定配置(可选)")
    private String platformSpecific;

    @Schema(description = "步骤标题")
    private String title;

    @Schema(description = "是否已完成")
    private boolean completed = false;

    @Schema(description = "步骤输出")
    private String output;

    public GenerationStep() {
    }

    public GenerationStep(StepType type, String title) {
        this.type = type;
        this.title = title;
    }

    /**
     * 追加一个依赖步骤索引, 便于链式构建。
     */
    public GenerationStep dependsOn(int index) {
        if (this.dependencies == null) {
            this.dependencies = new ArrayList<>();
        }
        this.dependencies.add(index);
        return this;
    }
}
