package com.marketing.generator.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 用户登录记录
 */
@Data
@TableName("sys_user_login_log")
@Schema(description = "用户登录记录")
public class SysUserLoginLog {

    @TableId(type = IdType.AUTO)
    private Long id;

    @Schema(description = "用户ID")
    private Long userId;

    @Schema(description = "登录用户名")
    private String username;

    @Schema(description = "1成功 0失败")
    private Integer success;

    @Schema(description = "登录IP")
    private String ip;

    @Schema(description = "客户端 UA")
    private String userAgent;

    @Schema(description = "结果说明")
    private String message;

    @Schema(description = "登录时间")
    private LocalDateTime createTime;
}
