package com.marketing.generator.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import lombok.Data;

import java.math.BigDecimal;

@Data
@Schema(description = "语音合成请求")
public class TtsRequestDTO {

    @Schema(description = "合成文本", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotBlank(message = "text不能为空")
    private String text;

    @Schema(description = "音色ID(voice_models.voice_id)；voicedesign/voiceclone 模式可不传")
    private String voiceId;

    @Schema(description = "TTS模型: mimo-v2.5-tts(预置音色) / mimo-v2.5-tts-voicedesign(文本设计) / mimo-v2.5-tts-voiceclone(音频复刻)",
            example = "mimo-v2.5-tts", defaultValue = "mimo-v2.5-tts")
    private String model;

    @Schema(description = "音色描述(voicedesign模型必填)，用自然语言描述目标音色特征")
    private String voiceDescription;

    @Schema(description = "参考音频Base64(voiceclone模型必填)，用于音色复刻")
    private String sampleAudioBase64;

    @Schema(description = "语速(0.5-2.0)", example = "1.0")
    private BigDecimal speed;

    @Schema(description = "语调(0.5-2.0)", example = "1.0")
    private BigDecimal pitch;

    @Schema(description = "音量(0-100)", example = "80")
    private Integer volume;
}
