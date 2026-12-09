package com.marketing.generator.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.Set;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Schema(description = "图片生成参数")
public class ImageGenParams {

    public static final String DEFAULT_MODEL = "image-01";
    public static final String LIVE_MODEL = "image-01-live";
    public static final String DEFAULT_ASPECT_RATIO = "1:1";

    private static final Set<String> ALLOWED_MODELS = Set.of("image-01", "image-01-live");
    private static final Set<String> ALLOWED_RATIOS =
            Set.of("1:1", "16:9", "4:3", "3:2", "2:3", "3:4", "9:16", "21:9");
    private static final Set<String> ALLOWED_STYLES =
            Set.of("漫画", "元气", "中世纪", "水彩");

    @Schema(description = "图片模型", example = "image-01")
    private String model;

    @Schema(description = "画风设置(仅 image-01-live 生效)", example = "国风")
    private String style;

    @Schema(description = "图像宽高比", example = "1:1")
    private String aspectRatio;

    @Schema(description = "单次生成图片数量(1-9)", example = "1")
    private Integer n;

    public static ImageGenParams defaults() {
        return ImageGenParams.builder()
                .model(DEFAULT_MODEL)
                .style(null)
                .aspectRatio(DEFAULT_ASPECT_RATIO)
                .n(1)
                .build();
    }

    public ImageGenParams normalized() {
        String m = (model != null && ALLOWED_MODELS.contains(model)) ? model : DEFAULT_MODEL;
        String ratio = (aspectRatio != null && ALLOWED_RATIOS.contains(aspectRatio))
                ? aspectRatio : DEFAULT_ASPECT_RATIO;
        if ("21:9".equals(ratio) && !DEFAULT_MODEL.equals(m)) {
            ratio = DEFAULT_ASPECT_RATIO;
        }
        int count = n == null ? 1 : n;
        if (count < 1) {
            count = 1;
        }
        if (count > 9) {
            count = 9;
        }
        String st = LIVE_MODEL.equals(m) && style != null && ALLOWED_STYLES.contains(style) ? style : null;
        return ImageGenParams.builder()
                .model(m)
                .style(st)
                .aspectRatio(ratio)
                .n(count)
                .build();
    }
}
