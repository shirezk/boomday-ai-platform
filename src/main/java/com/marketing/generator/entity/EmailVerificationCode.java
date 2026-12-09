package com.marketing.generator.entity;

import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("email_verification_code")
@Schema(description = "邮箱验证码")
public class EmailVerificationCode {

    @TableId(type = IdType.AUTO)
    @Schema(description = "主键ID")
    private Long id;

    @Schema(description = "邮箱地址")
    private String email;

    @Schema(description = "验证码")
    private String code;

    @Schema(description = "用途: register/reset_password")
    private String purpose;

    @Schema(description = "过期时间")
    private LocalDateTime expireAt;

    @Schema(description = "是否已使用: 1是 0否")
    private Integer used;

    @TableField(fill = FieldFill.INSERT)
    @Schema(description = "创建时间")
    private LocalDateTime createTime;
}
