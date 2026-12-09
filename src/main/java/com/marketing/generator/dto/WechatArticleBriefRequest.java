package com.marketing.generator.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

/**
 * 公众号文章选题简报请求。
 */
@Data
@Schema(description = "公众号文章选题简报请求")
public class WechatArticleBriefRequest {

    @Schema(description = "公众号/品牌名称")
    private String brand;

    @Schema(description = "文章主题")
    private String topic;

    @Schema(description = "目标读者")
    private String targetUser;

    @Schema(description = "内容品类：科技数码/资讯政务/文化情感/财经财富/知识科普/时尚生活/美食旅行/人物特稿/影视剧评/活动营销")
    private String category;

    @Schema(description = "账号类型：个人号/官号")
    private String accountType;

    @Schema(description = "人设锚点：犀利/老练/温柔/理性冷静")
    private String persona;

    @Schema(description = "情绪强度：低强度着色/明显态度")
    private String emotionLevel;

    @Schema(description = "硬信息与可用素材")
    private String hardInfo;

    @Schema(description = "目标字数")
    private Integer wordCount;

    @Schema(description = "大模型编码")
    private String llmModel;
}
