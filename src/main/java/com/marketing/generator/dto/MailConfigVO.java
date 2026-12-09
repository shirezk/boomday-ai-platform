package com.marketing.generator.dto;

import com.marketing.generator.entity.SysMailConfig;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@Schema(description = "邮件配置视图")
public class MailConfigVO {

    @Schema(description = "主键ID", example = "1")
    private Long id;

    @Schema(description = "配置名称", example = "163企业邮箱")
    private String name;

    @Schema(description = "邮箱服务商", example = "163")
    private String provider;

    @Schema(description = "SMTP主机", example = "smtp.163.com")
    private String host;

    @Schema(description = "SMTP端口", example = "465")
    private Integer port;

    @Schema(description = "发件邮箱账号", example = "noreply@163.com")
    private String username;

    @Schema(description = "脱敏SMTP授权码(保留前2后2字符)", example = "ab****cd")
    private String passwordMasked;

    @Schema(description = "发件人地址", example = "noreply@163.com")
    private String fromAddress;

    @Schema(description = "是否使用SSL: 1是 0否", example = "1")
    private Integer ssl;

    @Schema(description = "是否启用: 1启用 0禁用", example = "1")
    private Integer enabled;

    @Schema(description = "备注", example = "正式环境邮箱")
    private String remark;

    @Schema(description = "创建时间", example = "2025-06-23T10:00:00")
    private LocalDateTime createTime;

    @Schema(description = "更新时间", example = "2025-06-23T10:00:00")
    private LocalDateTime updateTime;

    public static MailConfigVO from(SysMailConfig entity) {
        MailConfigVO vo = new MailConfigVO();
        vo.setId(entity.getId());
        vo.setName(entity.getName());
        vo.setProvider(entity.getProvider());
        vo.setHost(entity.getHost());
        vo.setPort(entity.getPort());
        vo.setUsername(entity.getUsername());
        vo.setPasswordMasked(mask(entity.getPassword()));
        vo.setFromAddress(entity.getFromAddress());
        vo.setSsl(entity.getUseSsl());
        vo.setEnabled(entity.getEnabled());
        vo.setRemark(entity.getRemark());
        vo.setCreateTime(entity.getCreateTime());
        vo.setUpdateTime(entity.getUpdateTime());
        return vo;
    }

    private static String mask(String value) {
        if (value == null || value.isEmpty()) {
            return "****";
        }
        int len = value.length();
        if (len <= 4) {
            return "****";
        }
        return value.substring(0, 2) + "****" + value.substring(len - 2);
    }
}
