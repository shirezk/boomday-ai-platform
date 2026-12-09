package com.marketing.generator.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import lombok.Data;

@Data
@Schema(description = "图像审核请求")
public class AuditImageRequest {

    @Schema(description = "图像URL", example = "https://example.com/image.png")
    @NotBlank(message = "图像URL不能为空")
    private String imageUrl;
}
