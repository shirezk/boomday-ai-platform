package com.marketing.generator.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class CanvasAnimationResultVO {

    private String htmlCode;
    private String cssCode;
    private String jsCode;
    private String fullCode;
    private String description;
    private String style;
    private Integer width;
    private Integer height;
    private List<AnimationEffect> effects;

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class AnimationEffect {
        private String name;
        private String type;
        private String description;
    }
}
