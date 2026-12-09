package com.marketing.generator.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.util.List;

@Data
@Schema(description = "抖音视频脚本")
public class DouyinScript {

    @Schema(description = "脚本标题", example = "夏季防晒好物推荐")
    private String title;

    @Schema(description = "脚本正文内容", example = "开头3秒抓住眼球...")
    private String scriptContent;

    @Schema(description = "视频生成提示词", example = "夏日海边, 防晒霜特写, 阳光明媚")
    private String videoPrompt;

    @Schema(description = "标签列表", example = "[\"防晒\",\"夏日好物\"]")
    private List<String> tags;
}
