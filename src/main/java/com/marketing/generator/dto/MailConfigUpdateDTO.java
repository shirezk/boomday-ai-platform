package com.marketing.generator.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

@Data
@Schema(description = "邮件配置更新请求")
public class MailConfigUpdateDTO {

    @Schema(description = "配置名称", example = "163企业邮箱")
    private String name;

    @Schema(description = "邮箱服务商: 163/gmail/custom", example = "163")
    private String provider;

    @Schema(description = "SMTP主机", example = "smtp.163.com")
    private String host;

    @Schema(description = "SMTP端口", example = "465")
    private Integer port;

    @Schema(description = "发件邮箱账号", example = "noreply@163.com")
    private String username;

    @Schema(description = "SMTP授权码(明文,为空则不修改,非空则重新加密入库)", example = "新授权码xxxx")
    private String password;

    @Schema(description = "发件人地址", example = "noreply@163.com")
    private String fromAddress;

    @Schema(description = "是否使用SSL: 1是 0否", example = "1")
    private Integer ssl;

    @Schema(description = "是否启用: 1启用 0禁用", example = "1")
    private Integer enabled;

    @Schema(description = "备注", example = "轮换后的授权码")
    private String remark;
}
