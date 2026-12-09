package com.marketing.generator.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.util.ArrayList;
import java.util.List;

@Data
@Schema(description = "语音识别结果")
public class RecognitionResult {

    @Schema(description = "识别文本")
    private String text;

    @Schema(description = "时间戳分段")
    private List<Segment> timestamps = new ArrayList<>();

    @Data
    @Schema(description = "语音分段")
    public static class Segment {

        @Schema(description = "开始时间(毫秒)", example = "0")
        private Long start;

        @Schema(description = "结束时间(毫秒)", example = "1200")
        private Long end;

        @Schema(description = "分段文本")
        private String text;
    }
}
