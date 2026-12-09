package com.marketing.generator.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("sys_llm_model")
@Schema(description = "LLM大模型配置")
public class SysLlmModel {

    @TableId(type = IdType.AUTO)
    @Schema(description = "主键ID")
    private Long id;

    @Schema(description = "模型编码(唯一)")
    private String code;

    @Schema(description = "模型名称")
    private String name;

    @Schema(description = "API Key provider")
    private String provider;

    @Schema(description = "厂商展示名: MiniMax/智谱/字节")
    private String vendorName;

    @Schema(description = "实际模型名")
    private String modelName;

    @Schema(description = "模型类型: text/tts/asr/voice_clone/voice_design/image/video")
    private String modelType;

    @Schema(description = "子类型")
    private String modelSubtype;

    @Schema(description = "API端点URL")
    private String endpoint;

    @Schema(description = "计费配置(JSON字符串)")
    private String priceConfig;

    @Schema(description = "降级模型ID")
    private Long fallbackModelId;

    @Schema(description = "超时时间(毫秒)")
    private Integer timeoutMs;

    @Schema(description = "最大输出token数")
    private Integer maxTokens;

    @Schema(description = "并发限制")
    private Integer concurrentLimit;

    @Schema(description = "是否推荐: 0否 1是")
    private Integer isRecommended;

    @Schema(description = "平均响应时间(ms)")
    private Integer avgResponseMs;

    @Schema(description = "积分消耗")
    private Integer pointsCost;

    @Schema(description = "视频时长限制(秒)")
    private Integer videoDuration;

    @Schema(description = "视频宽高比(如 9:16, 16:9)")
    private String videoAspectRatio;

    @Schema(description = "视频默认画质 speed/quality")
    private String videoQualityDefault;

    @Schema(description = "画质可选项(逗号分隔)")
    private String videoQualityOptions;

    @Schema(description = "视频默认帧率 30/60")
    private Integer videoFpsDefault;

    @Schema(description = "帧率可选项(逗号分隔)")
    private String videoFpsOptions;

    @Schema(description = "视频默认分辨率(如 1920x1080)")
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
    private java.math.BigDecimal pricePerSecond;

    @Schema(description = "是否启用: 1启用 0禁用")
    private Integer enabled;

    @Schema(description = "排序")
    private Integer sortOrder;

    @Schema(description = "备注")
    private String remark;

    @Schema(description = "自动降级: 1开启 0关闭")
    private Integer autoFallback;

    @Schema(description = "最近健康状态: healthy/unhealthy/unknown")
    private String lastHealthStatus;

    @Schema(description = "最近检查时间")
    private LocalDateTime lastHealthTime;

    @Schema(description = "创建时间")
    private LocalDateTime createTime;

    @Schema(description = "更新时间")
    private LocalDateTime updateTime;
}
