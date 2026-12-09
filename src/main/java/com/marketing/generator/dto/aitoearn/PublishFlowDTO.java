package com.marketing.generator.dto.aitoearn;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

@Data
@Schema(description = "AiToEarn 发布流创建请求")
public class PublishFlowDTO {

    @Schema(description = "标题", example = "AI 赋能内容创作新趋势")
    private String title;

    @Schema(description = "正文内容（Markdown/HTML）", example = "## 正文标题\n这是正文...")
    private String body;

    @Schema(description = "媒体资源 URL 列表（图片/视频）")
    private List<String> mediaUrls;

    @Schema(description = "目标平台标识列表", example = "[\"douyin\",\"xiaohongshu\"]")
    private List<String> platforms;

    @Schema(description = "各平台使用的远端账号ID映射: platform -> aitoearnAccountId（可选）")
    private Map<String, String> platformAccounts;

    @Schema(description = "定时发布时间（为空表示立即发布）", example = "2025-07-10T10:00:00")
    private LocalDateTime scheduledAt;
}
