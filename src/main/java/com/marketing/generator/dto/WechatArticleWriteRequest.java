package com.marketing.generator.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

/**
 * 公众号文章正文生成请求。
 */
@Data
@Schema(description = "公众号文章正文生成请求")
public class WechatArticleWriteRequest {

    @Schema(description = "拟定标题")
    private String title;

    @Schema(description = "文章主题")
    private String topic;

    @Schema(description = "内容品类")
    private String category;

    @Schema(description = "账号类型：个人号/官号")
    private String accountType;

    @Schema(description = "人设锚点")
    private String persona;

    @Schema(description = "情绪强度")
    private String emotionLevel;

    @Schema(description = "选题简报 JSON")
    private String briefJson;

    @Schema(description = "文章大纲 JSON")
    private String outlineJson;

    @Schema(description = "硬信息与可用素材")
    private String hardInfo;

    @Schema(description = "目标字数")
    private Integer wordCount;

    @Schema(description = "补充要求")
    private String extra;

    @Schema(description = "大模型编码")
    private String llmModel;
}
