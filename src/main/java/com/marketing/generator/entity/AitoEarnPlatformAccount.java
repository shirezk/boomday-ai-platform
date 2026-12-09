package com.marketing.generator.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("aitoearn_platform_account")
@Schema(description = "平台账号")
public class AitoEarnPlatformAccount {

    @Schema(description = "主键")
    private Long id;

    @Schema(description = "用户ID")
    private Long userId;

    @Schema(description = "平台代码")
    private String platform;

    @Schema(description = "AiToEarn账号ID")
    private String aitoearnAccountId;

    @Schema(description = "账号名称")
    private String accountName;

    @Schema(description = "账号头像URL")
    private String avatar;

    @Schema(description = "访问令牌(AES加密)")
    private String accessToken;

    @Schema(description = "刷新令牌(AES加密)")
    private String refreshToken;

    @Schema(description = "令牌过期时间")
    private LocalDateTime expiresAt;

    @Schema(description = "状态: active/expired/disabled")
    private String status;

    @Schema(description = "创建时间")
    private LocalDateTime createdAt;

    @Schema(description = "更新时间")
    private LocalDateTime updatedAt;
}
