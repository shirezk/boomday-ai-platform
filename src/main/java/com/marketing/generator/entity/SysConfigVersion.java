package com.marketing.generator.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 配置中心版本快照
 */
@Data
@TableName("sys_config_version")
@Schema(description = "配置版本快照")
public class SysConfigVersion {

    @TableId(type = IdType.AUTO)
    private Long id;

    @Schema(description = "配置分组")
    private String configGroup;

    @Schema(description = "分组配置快照(JSON)")
    private String snapshot;

    @Schema(description = "操作人")
    private String operator;

    @Schema(description = "变更说明")
    private String changeSummary;

    @Schema(description = "创建时间")
    private LocalDateTime createTime;
}
