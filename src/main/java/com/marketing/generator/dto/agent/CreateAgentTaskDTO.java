package com.marketing.generator.dto.agent;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import lombok.Data;

/**
 * 创建 AI Agent 任务请求 DTO。
 */
@Data
@Schema(description = "创建Agent任务请求")
public class CreateAgentTaskDTO {

    @Schema(description = "用户首条消息", example = "帮我生成一篇小红书种草文案")
    @NotBlank(message = "prompt不能为空")
    private String prompt;
}
