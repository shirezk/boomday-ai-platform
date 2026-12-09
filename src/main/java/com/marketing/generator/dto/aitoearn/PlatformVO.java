package com.marketing.generator.dto.aitoearn;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

@Data
@Schema(description = "AiToEarn 平台元数据")
public class PlatformVO {

    @Schema(description = "平台标识", example = "douyin")
    private String id;

    @Schema(description = "平台名称", example = "抖音")
    private String name;

    @Schema(description = "平台图标 URL")
    private String icon;

    @Schema(description = "是否已授权: true 已授权 / false 未授权", example = "true")
    private Boolean authorized;

    @Schema(description = "授权状态: ok / expired / pending / unauthorized", example = "ok")
    private String status;
}
