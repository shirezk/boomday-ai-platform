package com.marketing.generator.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

@Data
@Schema(description = "提示词分页查询")
public class PromptPageQuery {

    @Schema(description = "页码", example = "1")
    private Long current = 1L;

    @Schema(description = "每页条数", example = "10")
    private Long size = 10L;

    @Schema(description = "平台/用途(可选过滤)", example = "xhs")
    private String platform;

    @Schema(description = "所属频道(可选过滤)", example = "xiaohongshu")
    private String channel;

    @Schema(description = "所属模块(可选过滤): marketing/chatbot 等", example = "marketing")
    private String module;

    @Schema(description = "类型(可选过滤): system/user/default", example = "system")
    private String promptType;

    @Schema(description = "提示词编码(可选过滤)", example = "xhs_system")
    private String code;

    @Schema(description = "发布状态(可选过滤): draft/published/offline", example = "published")
    private String promptStatus;
}
