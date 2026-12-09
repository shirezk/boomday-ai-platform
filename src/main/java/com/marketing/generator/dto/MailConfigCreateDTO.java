package com.marketing.generator.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Data
@Schema(description = "邮件配置创建请求")
public class MailConfigCreateDTO {

    @Schema(description = "配置名称", example = "163企业邮箱", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotBlank(message = "name不能为空")
    private String name;

    @Schema(description = "邮箱服务商: 163/gmail/custom", example = "163", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotBlank(message = "provider不能为空")
    private String provider;

    @Schema(description = "SMTP主机", example = "smtp.163.com", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotBlank(message = "host不能为空")
    private String host;

    @Schema(description = "SMTP端口", example = "465", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotNull(message = "port不能为空")
    private Integer port;

    @Schema(description = "发件邮箱账号", example = "noreply@163.com", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotBlank(message = "username不能为空")
    private String username;

    @Schema(description = "SMTP授权码(明文)", example = "授权码xxxx", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotBlank(message = "password不能为空")
    private String password;

    @Schema(description = "发件人地址", example = "noreply@163.com")
    private String fromAddress;

    @Schema(description = "是否使用SSL: 1是 0否", example = "1")
    private Integer ssl = 0;

    @Schema(description = "是否启用: 1启用 0禁用", example = "1")
    private Integer enabled = 1;

    @Schema(description = "备注")
    private String remark;
}
