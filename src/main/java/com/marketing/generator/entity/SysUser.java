package com.marketing.generator.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import com.fasterxml.jackson.annotation.JsonIgnore;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("sys_user")
@Schema(description = "系统用户")
public class SysUser {

    @Schema(description = "主键ID")
    private Long id;

    @Schema(description = "登录用户名")
    private String username;

    @JsonIgnore
    @Schema(description = "密码(BCrypt哈希)", hidden = true)
    private String password;

    @Schema(description = "昵称")
    private String nickname;

    @Schema(description = "状态: 1启用 0禁用")
    private Integer status;

    @Schema(description = "邮箱")
    private String email;

    @Schema(description = "积分余额")
    private Integer points;

    @Schema(description = "会员等级: 1免费 2专业 3企业")
    private Integer membershipLevel;

    @Schema(description = "会员到期时间")
    private LocalDateTime membershipExpire;

    @Schema(description = "累计消耗积分")
    private Integer totalCreditConsumed;

    @Schema(description = "常用模块偏好(JSON字符串)")
    private String preferredModules;

    @Schema(description = "最后使用的模块")
    private String lastModuleUsed;

    @Schema(description = "最近登录时间")
    private LocalDateTime lastLoginAt;

    @Schema(description = "最近登录IP")
    private String lastLoginIp;

    @Schema(description = "头像URL")
    private String avatar;

    @Schema(description = "手机号")
    private String phone;

    @JsonIgnore
    @Schema(description = "A9 TOTP密钥(未启用时为空)", hidden = true)
    private String mfaSecret;

    @Schema(description = "A9 是否启用MFA: 0否 1是")
    private Integer mfaEnabled;

    @Schema(description = "体验模式是否不限次: 0限制 1不限")
    private Integer experienceUnlimited;

    @Schema(description = "创建时间")
    private LocalDateTime createTime;

    @Schema(description = "更新时间")
    private LocalDateTime updateTime;
}
