package com.marketing.generator.entity;

import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * B5 工作空间成员。本批次只落地成员与写入接口，既有查询仍按 user_id 过滤。
 */
@Data
@TableName("workspace_member")
public class WorkspaceMember {

    @TableId(type = IdType.AUTO)
    private Long id;

    private Long workspaceId;

    private Long userId;

    /** owner / admin / member */
    private String role;

    private Integer status;

    @TableField(fill = FieldFill.INSERT)
    private LocalDateTime createdAt;

    @TableField(fill = FieldFill.INSERT_UPDATE)
    private LocalDateTime updatedAt;
}
