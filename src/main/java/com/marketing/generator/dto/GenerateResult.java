package com.marketing.generator.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Schema(description = "内容生成结果")
public class GenerateResult {

    @Schema(description = "目标平台", example = "小红书")
    private String platform;

    @Schema(description = "Markdown文案", example = "# 夏季防晒好物推荐\n...")
    private String content;

    @Schema(description = "配图URL列表", example = "[\"https://cdn.example.com/1.png\"]")
    private List<String> imageUrls;

    @Schema(description = "视频URL", example = "https://cdn.example.com/video.mp4")
    private String videoUrl;

    @Schema(description = "音频URL", example = "/files/voice/20261122/xxx.wav")
    private String audioUrl;

    @Schema(description = "封面URL", example = "https://cdn.example.com/cover.png")
    private String coverUrl;

    @Schema(description = "视频异步任务ID", example = "task-abc123")
    private String taskId;

    @Schema(description = "脚本标题", example = "夏季防晒好物推荐")
    private String scriptTitle;

    @Schema(description = "脚本内容", example = "开头3秒抓住眼球...")
    private String scriptContent;

    @Schema(description = "标签列表", example = "[\"防晒\",\"夏日好物\"]")
    private List<String> tags;

    @Schema(description = "完整Prompt(system+user拼接)")
    private String fullPrompt;

    @Schema(description = "内容是否因超出平台字数上限而被截断", example = "false")
    private Boolean truncated;

    @Schema(description = "截断/校验提示信息", example = "已截断至 1000 字")
    private String message;

    @Schema(description = "本次生成是否参考了品牌联网搜索结果", example = "true")
    private Boolean brandSearchUsed;

    @Schema(description = "品牌联网搜索来源列表")
    private List<BrandSearchSource> brandSearchSources;
}
