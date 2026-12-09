package com.marketing.generator.entity;

import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * A4 审核申诉单：用户对违规判定发起申诉，管理端复核后闭环并触达用户。
 */
@Data
@TableName("audit_appeal")
public class AuditAppeal {

    @TableId(type = IdType.AUTO)
    private Long id;

    private Long userId;

    private Long auditRecordId;

    private Long publishFlowId;

    private String reason;

    /** pending / approved / rejected */
    private String status;

    private Long handlerId;

    private String handleNote;

    private LocalDateTime handledAt;

    @TableField(fill = FieldFill.INSERT)
    private LocalDateTime createdAt;

    @TableField(fill = FieldFill.INSERT_UPDATE)
    private LocalDateTime updatedAt;
}
