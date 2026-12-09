package com.marketing.generator.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class CanvasAnimationRequest {

    private String description;
    private String style;
    private Integer width;
    private Integer height;
}
