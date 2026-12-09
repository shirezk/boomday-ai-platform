package com.marketing.generator.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

/**
 * 公众号文章发布前质检 / 去 AI 味请求。
 */
@Data
@Schema(description = "公众号文章质检请求")
public class WechatArticleReviewRequest {

    private String title;

    private String body;

    @Schema(description = "内容品类")
    private String category;

    @Schema(description = "账号类型：个人号/官号")
    private String accountType;

    @Schema(description = "大模型编码")
    private String llmModel;
}
