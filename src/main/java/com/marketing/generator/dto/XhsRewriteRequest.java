package com.marketing.generator.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.util.List;

@Data
@Schema(description = "小红书内容改写请求")
public class XhsRewriteRequest {

    private String title;
    private String body;
    private List<String> tags;
    private String scene;
    private String keyword;

    @Schema(description = "改写重点: title/body/all", example = "all")
    private String focus;
}
