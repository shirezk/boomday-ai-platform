package com.marketing.generator.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import lombok.Data;

@Data
@Schema(description = "智能客服对话请求")
public class ChatRequestDTO {

    @Schema(description = "会话ID，为空则创建新会话")
    private Long sessionId;

    @NotBlank(message = "消息内容不能为空")
    @Schema(description = "用户消息内容", requiredMode = Schema.RequiredMode.REQUIRED)
    private String message;
}
