package com.marketing.generator.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("sys_payment_config")
@Schema(description = "支付配置")
public class PaymentConfig {

    @TableId(type = IdType.AUTO)
    @Schema(description = "主键ID")
    private Long id;

    @Schema(description = "配置键(唯一)")
    private String configKey;

    @Schema(description = "配置值")
    private String configValue;

    @Schema(description = "中文名")
    private String configName;

    @Schema(description = "描述")
    private String configDesc;

    @Schema(description = "1=敏感字段,前端展示时脱敏")
    private Integer isSecret;

    @Schema(description = "是否启用: 1启用 0禁用")
    private Integer enabled;

    @Schema(description = "创建时间")
    private LocalDateTime createTime;

    @Schema(description = "更新时间")
    private LocalDateTime updateTime;
}
