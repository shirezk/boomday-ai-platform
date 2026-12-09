package com.marketing.generator.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 视频教程信息
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
@Schema(description = "视频教程信息")
public class TutorialVO {

    @Schema(description = "教程标题", example = "5分钟上手内容生成")
    private String title;

    @Schema(description = "教程描述", example = "从0到1快速生成第一篇营销文案。")
    private String description;

    @Schema(description = "视频地址", example = "https://example.com/tutorial.mp4")
    private String videoUrl;

    @Schema(description = "时长(秒)", example = "300")
    private Integer duration;

    @Schema(description = "所属分类", example = "快速入门")
    private String category;
}
