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
@Schema(description = "平台选项")
public class PlatformOption {

    @Schema(description = "平台名", example = "微博")
    private String platform;

    @Schema(description = "所需权限编码", example = "user:marketing:xiaohongshu")
    private String permission;

    @Schema(description = "是否需选视频模型", example = "false")
    private Boolean requireVideoModel;

    @Schema(description = "是否支持图片选项", example = "false")
    private Boolean supportImage;

    public static List<PlatformOption> allOptions() {
        return List.of(
                PlatformOption.builder().platform("小红书").permission("user:marketing:xiaohongshu").requireVideoModel(false).supportImage(true).build(),
                PlatformOption.builder().platform("抖音").permission("user:marketing:douyin").requireVideoModel(false).supportImage(false).build(),
                PlatformOption.builder().platform("抖音").permission("user:marketing:douyin").requireVideoModel(true).supportImage(false).build(),
                PlatformOption.builder().platform("B站").permission("user:marketing:bilibili").requireVideoModel(false).supportImage(false).build(),
                PlatformOption.builder().platform("微信公众号").permission("user:marketing:wechat").requireVideoModel(false).supportImage(false).build(),
                PlatformOption.builder().platform("微博").permission("user:marketing:weibo").requireVideoModel(false).supportImage(false).build(),
                PlatformOption.builder().platform("AI图片生成").permission("user:ai_image").requireVideoModel(false).supportImage(false).build(),
                PlatformOption.builder().platform("AI视频生成").permission("user:ai_video").requireVideoModel(true).supportImage(false).build(),
                PlatformOption.builder().platform("知乎").permission("user:marketing:zhihu").requireVideoModel(false).supportImage(false).build()
        );
    }
}
