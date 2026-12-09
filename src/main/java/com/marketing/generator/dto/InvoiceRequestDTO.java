package com.marketing.generator.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.math.BigDecimal;

@Data
@Schema(description = "B6 发票申请")
public class InvoiceRequestDTO {

    @NotNull(message = "工作空间ID不能为空")
    private Long workspaceId;

    @Schema(description = "关联订单ID(可选)")
    private Long orderId;

    @NotBlank(message = "发票抬头不能为空")
    @Schema(description = "发票抬头")
    private String title;

    @Schema(description = "税号")
    private String taxNo;

    @Schema(description = "开票金额(元)")
    private BigDecimal amount;

    @Schema(description = "接收邮箱")
    private String email;

    @Schema(description = "备注")
    private String note;
}
