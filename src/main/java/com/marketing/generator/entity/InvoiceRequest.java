package com.marketing.generator.entity;

import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * B6 发票申请记录：只做申请与状态流转，不接税控系统。
 */
@Data
@TableName("invoice_request")
public class InvoiceRequest {

    @TableId(type = IdType.AUTO)
    private Long id;

    private Long workspaceId;

    private Long userId;

    private Long orderId;

    private String title;

    private String taxNo;

    private BigDecimal amount;

    private String email;

    private String note;

    /** pending / issued / rejected */
    private String status;

    @TableField("invoice_no")
    private String invoiceNo;

    @TableField("file_url")
    private String fileUrl;

    @TableField("reject_reason")
    private String rejectReason;

    @TableField("handled_by")
    private Long handledBy;

    @TableField("handled_at")
    private LocalDateTime handledAt;

    @TableField(fill = FieldFill.INSERT)
    private LocalDateTime createdAt;

    @TableField(fill = FieldFill.INSERT_UPDATE)
    private LocalDateTime updatedAt;
}
