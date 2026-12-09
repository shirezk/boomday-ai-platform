package com.marketing.generator.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("sys_permission")
@Schema(description = "系统权限")
public class SysPermission {

    @Schema(description = "主键ID")
    private Long id;

    @Schema(description = "权限编码")
    private String code;

    @Schema(description = "权限名称")
    private String name;

    @Schema(description = "权限描述")
    private String description;

    @Schema(description = "所属平台")
    private String platform;

    @Schema(description = "创建时间")
    private LocalDateTime createTime;
}
