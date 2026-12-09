package com.marketing.generator.dto.publish;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

/**
 * 多平台发布创建请求
 */
@Data
@Schema(description = "多平台发布创建请求")
public class CreatePublishDTO {

    @Schema(description = "标题", example = "AI 赋能内容创作新趋势")
    private String title;

    @Schema(description = "正文内容", example = "## 正文\n这是发布正文...")
    private String body;

    @Schema(description = "媒体资源 URL 列表（图片/视频）")
    private List<String> mediaUrls;

    @Schema(description = "目标平台标识列表", example = "[\"douyin\",\"xiaohongshu\"]")
    private List<String> platforms;

    @Schema(description = "各平台使用的发布账号ID映射: platform -> aitoearn_platform_account.id（可选，缺省用平台默认账号）",
            example = "{\"douyin\":12,\"xiaohongshu\":15}")
    private Map<String, Long> platformAccounts;

    @Schema(description = "定时发布时间（为空表示立即发布）", example = "2026-07-10T10:00:00")
    private LocalDateTime scheduledAt;

    @Schema(description = "关联模板ID(可选)")
    private Long templateId;

    @Schema(description = "关联品牌ID(可选)")
    private Long brandId;

    @Schema(description = "关联生成任务ID(可选，用于模板/品牌归因)")
    private Long genTaskId;
}
