package com.marketing.generator.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("voice_models")
@Schema(description = "语音音色库")
public class VoiceModel {

    @TableId(type = IdType.AUTO)
    @Schema(description = "主键ID")
    private Long id;

    @Schema(description = "音色名称")
    private String name;

    @Schema(description = "提供商: mimo/alibaba/tencent")
    private String provider;

    @Schema(description = "提供商对应的音色ID")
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

    @Schema(description = "排序(asc)")
    private Integer sortOrder;

    @Schema(description = "是否启用: 1启用 0禁用")
    private Integer enabled;

    @Schema(description = "创建时间")
    private LocalDateTime createTime;

    @Schema(description = "更新时间")
    private LocalDateTime updateTime;
}
