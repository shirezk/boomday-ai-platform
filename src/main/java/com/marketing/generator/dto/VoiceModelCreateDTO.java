package com.marketing.generator.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import lombok.Data;

@Data
@Schema(description = "音色创建请求")
public class VoiceModelCreateDTO {

    @Schema(description = "音色名称", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotBlank(message = "name不能为空")
    private String name;

    @Schema(description = "提供商: mimo/alibaba/tencent", example = "mimo")
    private String provider = "mimo";

    @Schema(description = "提供商对应音色ID", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotBlank(message = "voiceId不能为空")
    private String voiceId;

    @Schema(description = "TTS模型类型: preset(预置音色)/voicedesign(文本设计)/voiceclone(音频复刻)", example = "preset")
    private String modelType = "preset";

    @Schema(description = "性别: male/female/neutral", example = "female")
    private String gender = "neutral";

    @Schema(description = "语言: zh/en/mixed", example = "zh")
    private String language = "zh";

    @Schema(description = "音色描述")
    private String description;

    @Schema(description = "试听音频URL")
    private String sampleAudioUrl;

    @Schema(description = "是否推荐: 0否 1是", example = "0")
    private Integer isRecommended = 0;

    @Schema(description = "排序", example = "0")
    private Integer sortOrder = 0;

    @Schema(description = "是否启用: 1启用 0禁用", example = "1")
    private Integer enabled = 1;
}
