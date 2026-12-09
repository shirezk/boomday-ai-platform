package com.marketing.generator.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("sys_config")
@Schema(description = "通用配置")
public class SysConfig {

    @Schema(description = "主键ID")
    private Long id;

    @Schema(description = "配置分组: billing/membership/system/register")
    private String configGroup;

    @Schema(description = "配置键")
    private String configKey;

    @Schema(description = "配置值")
    private String configValue;

    @Schema(description = "值类型: string/int/boolean")
    private String valueType;

    @Schema(description = "配置说明")
    private String description;

    @Schema(description = "是否启用: 1是 0否")
    private Integer enabled;

    @Schema(description = "创建时间")
    private LocalDateTime createTime;

    @Schema(description = "更新时间")
    private LocalDateTime updateTime;
}
