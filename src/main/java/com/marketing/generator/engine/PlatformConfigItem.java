package com.marketing.generator.engine;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.util.List;

/**
 * 单个平台的发布限制配置项。参数参照 AiToEarn 各平台真实限制。
 */
@Data
@Schema(description = "平台配置项")
public class PlatformConfigItem {

    @Schema(description = "平台代码, 如 rednote / douyin")
    private String platformCode;

    @Schema(description = "平台中文名称")
    private String name;

    @Schema(description = "平台图标标识")
    private String icon;

    @Schema(description = "标题最大长度(字符数)")
    private int maxTitleLength;

    @Schema(description = "正文最大长度(字符数), -1 表示不限制")
    private int maxBodyLength;

    @Schema(description = "图片比例, 如 3:4 / 1:1 / 16:9; null 表示不强制")
    private String imageRatio;

    @Schema(description = "视频最大时长(秒), null 表示不支持视频")
    private Integer videoMaxDuration;

    @Schema(description = "标签最大数量")
    private int tagsMax;

    @Schema(description = "支持的内容类型: text / image / video / mixed")
    private List<String> supportedContentTypes;
}
