package com.marketing.generator.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

@Data
@Schema(description = "提示词更新请求")
public class PromptUpdateDTO {

    @Schema(description = "提示词编码(唯一,为空则不修改)", example = "xhs_system")
    private String code;

    @Schema(description = "提示词名称", example = "小红书系统提示词")
    private String name;

    @Schema(description = "平台/用途", example = "xhs")
    private String platform;

    @Schema(description = "所属频道(可选)", example = "xiaohongshu")
    private String channel;

    @Schema(description = "所属模块/场景(可选)", example = "marketing")
    private String module;

    @Schema(description = "发布状态: draft草稿/published已发布/offline已下线", example = "published")
    private String promptStatus;

    @Schema(description = "类型: system/user/default", example = "system")
    private String promptType;

    @Schema(description = "关联模型", example = "deepseek-chat")
    private String model;

    @Schema(description = "提示词内容", example = "你是一个小红书文案写作助手...")
    private String content;

    @Schema(description = "是否启用: 1启用 0禁用", example = "1")
    private Integer enabled;

    @Schema(description = "备注", example = "默认系统提示词")
    private String remark;

    @Schema(description = "变更摘要", example = "优化了开头引导语")
    private String changeSummary;

    @Schema(description = "编辑人", example = "admin")
    private String operator;
}
