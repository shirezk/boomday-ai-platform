package com.marketing.generator.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

@Data
@Schema(description = "小红书选题简报请求")
public class XhsTopicPlanRequest {

    private String brand;
    private String product;
    private String targetUser;
    private String scene;
    private String keyword;

    @Schema(description = "补充要求")
    private String extra;
}
