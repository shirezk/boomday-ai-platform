package com.marketing.generator.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import lombok.Data;

import java.math.BigDecimal;

@Data
@Schema(description = "LLM大模型创建请求")
public class LlmModelCreateDTO {

    @Schema(description = "模型编码(唯一)", example = "deepseek-chat", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotBlank(message = "code不能为空")
    private String code;

    @Schema(description = "模型名称", example = "DeepSeek Chat", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotBlank(message = "name不能为空")
    private String name;

    @Schema(description = "API Key provider", example = "deepseek", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotBlank(message = "provider不能为空")
    private String provider;

    @Schema(description = "厂商展示名", example = "MiniMax")
    private String vendorName;

    @Schema(description = "实际模型名", example = "deepseek-chat", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotBlank(message = "modelName不能为空")
    private String modelName;

    @Schema(description = "模型类型: text/tts/asr/voice_clone/voice_design/image/video", example = "text")
    private String modelType = "text";

    @Schema(description = "API端点URL", example = "https://api.deepseek.com")
    private String endpoint;

    @Schema(description = "积分消耗", example = "1")
    private Integer pointsCost = 1;

    @Schema(description = "降级模型ID：主模型不可用时自动切换")
    private Long fallbackModelId;

    @Schema(description = "价格配置(JSON)")
    private String priceConfig;

    @Schema(description = "视频时长限制(秒) - 仅视频模型", example = "10")
    private Integer videoDuration;

    @Schema(description = "视频宽高比(如 9:16, 16:9) - 仅视频模型", example = "9:16")
    private String videoAspectRatio;

    @Schema(description = "视频默认画质 speed/quality")
    private String videoQualityDefault;

    @Schema(description = "画质可选项(逗号分隔)")
    private String videoQualityOptions;

    @Schema(description = "视频默认帧率 30/60")
    private Integer videoFpsDefault;

    @Schema(description = "帧率可选项(逗号分隔)")
    private String videoFpsOptions;

    @Schema(description = "视频默认分辨率")
    private String videoSizeDefault;

    @Schema(description = "分辨率可选项(逗号分隔)")
    private String videoSizeOptions;

    @Schema(description = "默认是否生成AI音效 0否1是")
    private Integer videoAudioDefault;

    @Schema(description = "是否支持AI音效 0不支持1支持")
    private Integer videoAudioSupported;

    @Schema(description = "是否支持首帧图生视频 0不支持1支持")
    private Integer videoI2vSupported;

    @Schema(description = "是否支持尾帧 0不支持1支持")
    private Integer videoLastFrameSupported;

    @Schema(description = "单条成片建议最大镜头数")
    private Integer videoMaxShots;

    @Schema(description = "能力扩展JSON")
    private String videoCapabilitiesJson;

    @Schema(description = "第三方成本参考(元/秒)")
    private BigDecimal pricePerSecond;

    @Schema(description = "是否启用: 1启用 0禁用", example = "1")
    private Integer enabled = 1;

    @Schema(description = "排序", example = "0")
    private Integer sortOrder = 0;

    @Schema(description = "备注")
    private String remark;
}
