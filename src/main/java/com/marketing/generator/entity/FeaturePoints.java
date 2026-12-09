package com.marketing.generator.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("sys_feature_points")
@Schema(description = "功能积分配置")
public class FeaturePoints {

    @TableId(type = IdType.AUTO)
    @Schema(description = "主键ID")
    private Long id;

    @Schema(description = "功能编码(唯一)")
    private String featureCode;

    @Schema(description = "功能名称")
    private String featureName;

    @Schema(description = "所属模块: voice/office/code/translate/chatbot")
    private String module;

    @Schema(description = "功能分类: ai_create/office/voice/code/translate/chatbot/marketing")
    private String category;

    @Schema(description = "单次调用消耗积分")
    private Integer pointsCost;

    @Schema(description = "是否启用: 1启用 0禁用")
    private Integer enabled;

    @Schema(description = "备注")
    private String remark;

    @Schema(description = "创建时间")
    private LocalDateTime createTime;

    @Schema(description = "更新时间")
    private LocalDateTime updateTime;
}
