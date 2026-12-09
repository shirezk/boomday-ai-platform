package com.marketing.generator.dto;

import com.marketing.generator.entity.SysLlmModel;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
@Schema(description = "LLM大模型视图")
public class LlmModelVO {

    @Schema(description = "主键ID", example = "1")
    private Long id;

    @Schema(description = "模型编码(唯一)", example = "deepseek-chat")
    private String code;

    @Schema(description = "模型名称", example = "DeepSeek Chat")
    private String name;

    @Schema(description = "API Key provider", example = "deepseek")
    private String provider;

    @Schema(description = "厂商展示名", example = "MiniMax")
    private String vendorName;

    @Schema(description = "实际模型名", example = "deepseek-chat")
    private String modelName;

    @Schema(description = "模型类型: text/tts/asr/voice_clone/voice_design/image/video", example = "text")
    private String modelType;

    @Schema(description = "子类型", example = "chat")
    private String modelSubtype;

    @Schema(description = "API端点URL", example = "https://api.deepseek.com")
    private String endpoint;

    @Schema(description = "计费配置(JSON字符串)")
    private String priceConfig;

    @Schema(description = "降级模型ID", example = "2")
    private Long fallbackModelId;

    @Schema(description = "超时时间(毫秒)", example = "30000")
    private Integer timeoutMs;

    @Schema(description = "最大输出token数", example = "4096")
    private Integer maxTokens;

    @Schema(description = "并发限制", example = "10")
    private Integer concurrentLimit;

    @Schema(description = "是否推荐: 0否 1是", example = "1")
    private Integer isRecommended;

    @Schema(description = "平均响应时间(ms)", example = "1200")
    private Integer avgResponseMs;

    @Schema(description = "积分消耗", example = "1")
    private Integer pointsCost;

    @Schema(description = "视频时长限制(秒) - 仅视频模型", example = "10")
    private Integer videoDuration;

    @Schema(description = "视频宽高比(如 9:16, 16:9) - 仅视频模型", example = "9:16")
    private String videoAspectRatio;

    private String videoQualityDefault;

    private String videoQualityOptions;

    private Integer videoFpsDefault;

    private String videoFpsOptions;

    private String videoSizeDefault;

    private String videoSizeOptions;

    private Integer videoAudioDefault;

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
    private Integer enabled;

    @Schema(description = "排序", example = "0")
    private Integer sortOrder;

    @Schema(description = "备注", example = "主推模型")
    private String remark;

    @Schema(description = "自动降级: 1开启 0关闭")
    private Integer autoFallback;

    @Schema(description = "最近健康状态: healthy/unhealthy/unknown")
    private String lastHealthStatus;

    @Schema(description = "最近检查时间")
    private LocalDateTime lastHealthTime;

    @Schema(description = "创建时间", example = "2025-06-23T10:00:00")
    private LocalDateTime createTime;

    @Schema(description = "更新时间", example = "2025-06-23T10:00:00")
    private LocalDateTime updateTime;

    public static LlmModelVO from(SysLlmModel entity) {
        LlmModelVO vo = new LlmModelVO();
        vo.setId(entity.getId());
        vo.setCode(entity.getCode());
        vo.setName(entity.getName());
        vo.setProvider(entity.getProvider());
        vo.setVendorName(entity.getVendorName());
        vo.setModelName(entity.getModelName());
        vo.setModelType(entity.getModelType());
        vo.setModelSubtype(entity.getModelSubtype());
        vo.setEndpoint(entity.getEndpoint());
        vo.setPriceConfig(entity.getPriceConfig());
        vo.setFallbackModelId(entity.getFallbackModelId());
        vo.setTimeoutMs(entity.getTimeoutMs());
        vo.setMaxTokens(entity.getMaxTokens());
        vo.setConcurrentLimit(entity.getConcurrentLimit());
        vo.setIsRecommended(entity.getIsRecommended());
        vo.setAvgResponseMs(entity.getAvgResponseMs());
        vo.setPointsCost(entity.getPointsCost());
        vo.setVideoDuration(entity.getVideoDuration());
        vo.setVideoAspectRatio(entity.getVideoAspectRatio());
        vo.setVideoQualityDefault(entity.getVideoQualityDefault());
        vo.setVideoQualityOptions(entity.getVideoQualityOptions());
        vo.setVideoFpsDefault(entity.getVideoFpsDefault());
        vo.setVideoFpsOptions(entity.getVideoFpsOptions());
        vo.setVideoSizeDefault(entity.getVideoSizeDefault());
        vo.setVideoSizeOptions(entity.getVideoSizeOptions());
        vo.setVideoAudioDefault(entity.getVideoAudioDefault());
        vo.setVideoAudioSupported(entity.getVideoAudioSupported());
        vo.setVideoI2vSupported(entity.getVideoI2vSupported());
        vo.setVideoLastFrameSupported(entity.getVideoLastFrameSupported());
        vo.setVideoMaxShots(entity.getVideoMaxShots());
        vo.setVideoCapabilitiesJson(entity.getVideoCapabilitiesJson());
        vo.setPricePerSecond(entity.getPricePerSecond());
        vo.setEnabled(entity.getEnabled());
        vo.setSortOrder(entity.getSortOrder());
        vo.setRemark(entity.getRemark());
        vo.setAutoFallback(entity.getAutoFallback());
        vo.setLastHealthStatus(entity.getLastHealthStatus());
        vo.setLastHealthTime(entity.getLastHealthTime());
        vo.setCreateTime(entity.getCreateTime());
        vo.setUpdateTime(entity.getUpdateTime());
        return vo;
    }
}
