package com.marketing.generator.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import lombok.Data;

@Data
@Schema(description = "发票信息请求")
public class InvoiceInfoDTO {

    @NotBlank(message = "发票抬头不能为空")
    @Schema(description = "发票抬头")
    private String title;

    @Schema(description = "税号")
    private String taxNo;

    @Schema(description = "注册地址")
    private String address;

    @Schema(description = "电话")
    private String phone;

    @Schema(description = "开户行")
    private String bankName;

    @Schema(description = "银行账号")
    private String bankAccount;

    @Schema(description = "接收邮箱")
    private String email;
}
