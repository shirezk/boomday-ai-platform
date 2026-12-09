package com.marketing.generator.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("invoice_info")
@Schema(description = "发票信息")
public class InvoiceInfo {

    @TableId(type = IdType.AUTO)
    private Long id;

    private Long workspaceId;

    @Schema(description = "发票抬头")
    private String title;

    @Schema(description = "税号")
    private String taxNo;

    private String address;

    private String phone;

    private String bankName;

    private String bankAccount;

    private String email;

    private LocalDateTime createdAt;

    private LocalDateTime updatedAt;
}
