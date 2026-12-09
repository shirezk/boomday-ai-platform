package com.marketing.generator.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

@Data
@Schema(description = "音色更新请求")
public class VoiceModelUpdateDTO {

    @Schema(description = "音色名称")
    private String name;

    @Schema(description = "提供商: mimo/alibaba/tencent")
    private String provider;

    @Schema(description = "提供商对应音色ID")
    private String voiceId;

    @Schema(description = "TTS模型类型: preset(预置音色)/voicedesign(文本设计)/voiceclone(音频复刻)")
    private String modelType;

    @Schema(description = "性别: male/female/neutral")
    private String gender;

    @Schema(description = "语言: zh/en/mixed")
    private String language;

    @Schema(description = "音色描述")
    private String description;

    @Schema(description = "试听音频URL")
    private String sampleAudioUrl;

    @Schema(description = "是否推荐: 0否 1是")
    private Integer isRecommended;

    @Schema(description = "排序")
    private Integer sortOrder;

    @Schema(description = "是否启用: 1启用 0禁用")
    private Integer enabled;
}
