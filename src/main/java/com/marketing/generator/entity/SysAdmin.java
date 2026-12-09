package com.marketing.generator.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import com.fasterxml.jackson.annotation.JsonIgnore;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("sys_admin")
@Schema(description = "系统管理员")
public class SysAdmin {

    @Schema(description = "主键ID")
    private Long id;

    @Schema(description = "登录用户名")
    private String username;

    @JsonIgnore
    @Schema(description = "密码(BCrypt哈希)", hidden = true)
    private String password;

    @Schema(description = "昵称")
    private String nickname;

    @JsonIgnore
    @Schema(description = "Google Authenticator TOTP密钥", hidden = true)
    private String totpSecret;

    @Schema(description = "状态: 1启用 0禁用")
    private Integer status;

    @Schema(description = "创建时间")
    private LocalDateTime createTime;

    @Schema(description = "更新时间")
    private LocalDateTime updateTime;
}
