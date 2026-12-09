package com.marketing.generator.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

@Data
@Schema(description = "小红书封面策划请求")
public class XhsCoverPlanRequest {

    private String title;
    private String body;
    private String scene;

    @Schema(description = "封面风格偏好", example = "浅色便签风")
    private String style;
}
