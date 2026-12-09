package com.marketing.generator.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
@Schema(description = "文本审核请求")
public class AuditTextRequest {

    @Schema(description = "待审核文本内容", example = "这是一段需要审核的文本")
    @NotBlank(message = "文本内容不能为空")
    @Size(max = 50000, message = "文本内容过长")
    private String text;
}
