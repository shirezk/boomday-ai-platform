package com.marketing.generator.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("sys_mail_config")
@Schema(description = "邮件发送配置")
public class SysMailConfig {

    @TableId(type = IdType.AUTO)
    @Schema(description = "主键ID")
    private Long id;

    @Schema(description = "配置名称")
    private String name;

    @Schema(description = "邮箱服务商: 163/gmail/custom")
    private String provider;

    @Schema(description = "SMTP主机")
    private String host;

    @Schema(description = "SMTP端口")
    private Integer port;

    @Schema(description = "发件邮箱账号")
    private String username;

    @Schema(description = "SMTP授权码(AES密文)")
    private String password;

    @Schema(description = "发件人地址")
    private String fromAddress;

    @Schema(description = "是否使用SSL: 1是 0否")
    private Integer useSsl;

    @Schema(description = "是否启用: 1启用 0禁用")
    private Integer enabled;

    @Schema(description = "备注")
    private String remark;

    @Schema(description = "创建时间")
    private LocalDateTime createTime;

    @Schema(description = "更新时间")
    private LocalDateTime updateTime;
}
