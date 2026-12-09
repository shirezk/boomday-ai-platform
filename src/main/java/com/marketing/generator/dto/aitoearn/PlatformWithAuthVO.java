package com.marketing.generator.dto.aitoearn;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.util.ArrayList;
import java.util.List;

@Data
@Schema(description = "平台元数据 + 授权状态")
public class PlatformWithAuthVO {

    @Schema(description = "平台代码", example = "douyin")
    private String platformCode;

    @Schema(description = "平台名称", example = "抖音")
    private String name;

    @Schema(description = "平台图标")
    private String icon;

    @Schema(description = "是否已授权")
    private Boolean authorized;

    @Schema(description = "授权状态: active/expired/disabled")
    private String status;

    @Schema(description = "该平台下的全部已授权账号")
    private List<PlatformAccountVO> accounts = new ArrayList<>();
}
