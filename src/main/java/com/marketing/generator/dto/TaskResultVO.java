package com.marketing.generator.dto;

import cn.hutool.json.JSONUtil;
import com.marketing.generator.entity.GenTaskResult;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.util.Collections;
import java.util.List;

@Data
@Schema(description = "任务结果")
public class TaskResultVO {

    @Schema(description = "结果类型: text/image/video", example = "text")
    private String resultType;

    @Schema(description = "文本内容", example = "# 夏季防晒好物推荐 ...")
    private String content;

    @Schema(description = "图片URL列表", example = "[\"https://cdn.example.com/1.png\"]")
    private List<String> imageUrls;

    @Schema(description = "视频URL", example = "https://cdn.example.com/video.mp4")
    private String videoUrl;

    @Schema(description = "音频URL", example = "/files/voice/20261122/xxx.wav")
    private String audioUrl;

    @Schema(description = "封面URL", example = "https://cdn.example.com/cover.png")
    private String coverUrl;

    public static TaskResultVO from(GenTaskResult result) {
        TaskResultVO vo = new TaskResultVO();
        vo.setResultType(result.getResultType());
        vo.setContent(result.getContent());
        vo.setImageUrls(parseImageUrls(result.getImageUrls()));
        vo.setVideoUrl(result.getVideoUrl());
        vo.setAudioUrl(result.getAudioUrl());
        vo.setCoverUrl(result.getCoverUrl());
        return vo;
    }

    private static List<String> parseImageUrls(String raw) {
        if (raw == null || raw.isEmpty()) {
            return Collections.emptyList();
        }
        try {
            return JSONUtil.toList(raw, String.class);
        } catch (Exception e) {
            return Collections.emptyList();
        }
    }
}
