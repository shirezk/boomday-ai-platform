package com.marketing.generator.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("sys_user_permission")
@Schema(description = "用户-权限关联")
public class SysUserPermission {

    @Schema(description = "主键ID")
    private Long id;

    @Schema(description = "用户ID")
    private Long userId;

    @Schema(description = "权限ID")
    private Long permissionId;

    @Schema(description = "创建时间")
    private LocalDateTime createTime;
}
