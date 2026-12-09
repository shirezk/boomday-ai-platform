package com.marketing.generator.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import lombok.Data;

@Data
@Schema(description = "提示词创建请求")
public class PromptCreateDTO {

    @Schema(description = "提示词编码(唯一)", example = "xhs_system", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotBlank(message = "code不能为空")
    private String code;

    @Schema(description = "提示词名称", example = "小红书系统提示词", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotBlank(message = "name不能为空")
    private String name;

    @Schema(description = "平台/用途", example = "xhs")
    private String platform;

    @Schema(description = "所属频道(可选)", example = "xiaohongshu")
    private String channel;

    @Schema(description = "所属模块/场景(可选)", example = "marketing")
    private String module;

    @Schema(description = "发布状态: draft草稿/published已发布/offline已下线, 默认 draft",
            example = "draft")
    private String promptStatus;

    @Schema(description = "类型: system/user/default", example = "system")
    private String promptType;

    @Schema(description = "关联模型", example = "deepseek-chat")
    private String model;

    @Schema(description = "提示词内容", example = "你是一个小红书文案写作助手...", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotBlank(message = "content不能为空")
    private String content;

    @Schema(description = "是否启用: 1启用 0禁用", example = "1")
    private Integer enabled = 1;

    @Schema(description = "备注", example = "默认系统提示词")
    private String remark;
}
