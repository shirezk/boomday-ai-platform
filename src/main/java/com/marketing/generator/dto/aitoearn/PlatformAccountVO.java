package com.marketing.generator.dto.aitoearn;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@Schema(description = "平台账号信息")
public class PlatformAccountVO {

    @Schema(description = "账号主键ID")
    private Long id;

    @Schema(description = "平台代码", example = "douyin")
    private String platform;

    @Schema(description = "AiToEarn账号ID")
    private String aitoearnAccountId;

    @Schema(description = "账号名称")
    private String accountName;

    @Schema(description = "账号头像URL")
    private String avatar;

    @Schema(description = "状态: active/expired/disabled")
    private String status;

    @Schema(description = "令牌过期时间")
    private LocalDateTime expiresAt;

    @Schema(description = "是否已授权")
    private Boolean authorized;
}
