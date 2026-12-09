package com.marketing.generator.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("xhs_note_project")
@Schema(description = "小红书笔记项目")
public class XhsNoteProject {

    @TableId(type = IdType.AUTO)
    private Long id;

    @Schema(description = "用户ID")
    private Long userId;

    @Schema(description = "笔记标题")
    private String title;

    @Schema(description = "品牌")
    private String brand;

    @Schema(description = "产品/主题")
    private String topic;

    @Schema(description = "目标用户")
    private String targetUser;

    @Schema(description = "内容场景")
    private String scene;

    @Schema(description = "核心搜索词")
    private String keyword;

    @Schema(description = "正文")
    private String body;

    @Schema(description = "标签(逗号分隔)")
    private String tagsText;

    @Schema(description = "使用的大模型编码")
    private String llmModel;

    @Schema(description = "当前步骤 0-4")
    private Integer activeStep;

    @Schema(description = "状态 DRAFT/COMPLETED")
    private String status;

    @Schema(description = "选题简报JSON")
    private String topicPlanJson;

    @Schema(description = "封面方案JSON")
    private String coverPlanJson;

    @Schema(description = "置顶评论JSON")
    private String pinnedJson;

    @Schema(description = "封面图URL数组JSON")
    private String coverImagesJson;

    @Schema(description = "封面风格")
    private String coverStyle;

    @Schema(description = "封面比例")
    private String coverAspect;

    @Schema(description = "生图模型")
    private String imageModel;

    private LocalDateTime createTime;

    private LocalDateTime updateTime;
}
