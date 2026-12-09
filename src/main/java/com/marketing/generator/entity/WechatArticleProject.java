package com.marketing.generator.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 公众号文章项目：保存工作台每一步的输入与生成结果。
 */
@Data
@TableName("wechat_article_project")
@Schema(description = "公众号文章项目")
public class WechatArticleProject {

    @TableId(type = IdType.AUTO)
    private Long id;

    @Schema(description = "用户ID")
    private Long userId;

    @Schema(description = "文章标题")
    private String title;

    @Schema(description = "公众号/品牌名称")
    private String brand;

    @Schema(description = "文章主题")
    private String topic;

    @Schema(description = "目标读者")
    private String targetUser;

    @Schema(description = "内容品类")
    private String category;

    @Schema(description = "账号类型：个人号/官号")
    private String accountType;

    @Schema(description = "人设锚点")
    private String persona;

    @Schema(description = "情绪强度")
    private String emotionLevel;

    @Schema(description = "硬信息与素材")
    private String hardInfo;

    @Schema(description = "目标字数")
    private Integer wordCount;

    @Schema(description = "正文 Markdown")
    private String body;

    @Schema(description = "选题简报 JSON")
    private String briefJson;

    @Schema(description = "文章大纲 JSON")
    private String outlineJson;

    @Schema(description = "排版配色主题")
    private String layoutTheme;

    @Schema(description = "章节标题样式 A-F")
    private String headingStyle;

    @Schema(description = "封面图 URL 数组 JSON")
    private String coverImagesJson;

    @Schema(description = "封面生图提示词")
    private String coverPrompt;

    @Schema(description = "当前步骤 0-3")
    private Integer activeStep;

    @Schema(description = "状态 DRAFT/COMPLETED")
    private String status;

    @Schema(description = "使用的大模型编码")
    private String llmModel;

    private LocalDateTime createTime;

    private LocalDateTime updateTime;
}
