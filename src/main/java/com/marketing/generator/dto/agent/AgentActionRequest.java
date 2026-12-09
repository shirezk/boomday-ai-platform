package com.marketing.generator.dto.agent;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import lombok.Data;

import java.util.Map;

/**
 * 执行 Agent Action 请求体。
 */
@Data
@Schema(description = "执行Agent操作请求")
public class AgentActionRequest {

    @Schema(description = "操作ID(对应 AgentMessage.Action.id)", example = "publish")
    @NotBlank(message = "actionId不能为空")
    private String actionId;

    @Schema(description = "操作参数")
    private Map<String, Object> args;
}
