package com.marketing.generator.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

@Data
@Schema(description = "语音合成结果")
public class TtsResultVO {

    @Schema(description = "音频访问URL")
    private String audioUrl;

    @Schema(description = "任务标识(用于积分扣减追溯)")
    private Long taskId;

    @Schema(description = "消耗积分")
    private Integer pointsCost;
}
