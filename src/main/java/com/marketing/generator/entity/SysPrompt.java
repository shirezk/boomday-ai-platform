package com.marketing.generator.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
@TableName("sys_prompt")
@Schema(description = "提示词配置")
public class SysPrompt {

    @TableId(type = IdType.AUTO)
    @Schema(description = "主键ID")
    private Long id;

    @Schema(description = "提示词编码(唯一)")
    private String code;

    @Schema(description = "提示词名称")
    private String name;

    @Schema(description = "平台/用途")
    private String platform;

    @Schema(description = "频道标识(对应 sys_platform_channel.channel)")
    private String channel;

    @Schema(description = "类型: Skill/Fallback")
    private String promptType;

    @Schema(description = "所属模块, 默认 marketing")
    private String module;

    @Schema(description = "关联模型")
    private String model;

    @Schema(description = "提示词内容")
    private String content;

    @Schema(description = "变量定义(JSON字符串)")
    private String variables;

    @Schema(description = "是否A/B测试: 0否 1是")
    private Integer isAbTest;

    @Schema(description = "A/B测试配置(JSON字符串)")
    private String abTestConfig;

    @Schema(description = "调用次数")
    private Long callCount;

    @Schema(description = "平均延迟(ms)")
    private Integer avgLatencyMs;

    @Schema(description = "平均评分(1-5)")
    private BigDecimal avgRating;

    @Schema(description = "状态: draft/published/offline")
    @TableField("status")
    private String promptStatus;

    @Schema(description = "是否启用: 1启用 0禁用")
    private Integer enabled;

    @Schema(description = "备注")
    private String remark;

    @Schema(description = "分类(模板库用): 如 文案/视频/语音/办公/数据")
    private String category;

    @Schema(description = "标签(逗号分隔): 如 小红书,种草,爆款")
    private String tags;

    @Schema(description = "模板被使用次数(C端模板库点击使用)")
    private Integer usageCount;

    @Schema(description = "是否对C端可见: 1公开 0内部(系统/兜底模板)")
    private Integer isPublic;

    @Schema(description = "模板适用页面路径(模板库一键使用跳转)")
    private String targetPath;

    @Schema(description = "模板预填参数(JSON字符串)")
    private String targetParams;

    @Schema(description = "创建时间")
    private LocalDateTime createTime;

    @Schema(description = "更新时间")
    private LocalDateTime updateTime;
}
