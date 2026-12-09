package com.marketing.generator.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@Schema(description = "C端用户分页项")
public class UserPageVO {

    @Schema(description = "主键ID", example = "1")
    private Long id;

    @Schema(description = "用户名", example = "testuser")
    private String username;

    @Schema(description = "昵称", example = "测试用户")
    private String nickname;

    @Schema(description = "邮箱", example = "test@example.com")
    private String email;

    @Schema(description = "状态: 1启用 0禁用", example = "1")
    private Integer status;

    @Schema(description = "积分余额", example = "1000")
    private Integer points;

    @Schema(description = "会员等级", example = "2")
    private Integer membershipLevel;

    @Schema(description = "会员到期时间", example = "2025-12-31T23:59:59")
    private LocalDateTime membershipExpire;

    @Schema(description = "体验模式是否不限次: 0限制 1不限", example = "1")
    private Integer experienceUnlimited;

    @Schema(description = "创建时间", example = "2025-06-23T10:00:00")
    private LocalDateTime createTime;
}
