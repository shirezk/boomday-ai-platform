package com.marketing.generator.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Data
@Schema(description = "会话反馈请求")
public class SessionFeedbackDTO {

    @NotNull(message = "满意度不能为空")
    @Schema(description = "满意度: 1有帮助 -1无帮助 0中性", example = "1")
    private Integer satisfaction;

    @Schema(description = "反馈原因")
    private String reason;
}
