package com.marketing.generator.engine;

import com.marketing.generator.dto.ImageGenParams;
import com.marketing.generator.entity.CaseLibrary;
import lombok.Data;

import java.util.List;

@Data
public class GenerateContext {

    private String brand;
    /** 品牌档案提示词段落（语气/受众/禁用词/视觉等） */
    private String brandContext;
    private String platform;
    private String channel;
    private String taskType;
    private String hotTopic;
    private String videoModel;
    private Boolean withImage;
    private Long userId;
    private String llmModel;

    private ImageGenParams imageParams;
    private String imagePrompt;
    private String referenceImage;
    private String userPrompt;

    private String videoDuration;
    private String videoAspectRatio;
    private String videoMode;
    private String videoQuality;
    private Integer videoFps;
    private String videoSize;
    private Boolean videoWithAudio;

    private String formattedHot;
    private String hotAnalysis;
    private List<CaseLibrary> cases;

    private String fullSystemPrompt;
    private String fullUserPrompt;

    private Long taskId;
}
