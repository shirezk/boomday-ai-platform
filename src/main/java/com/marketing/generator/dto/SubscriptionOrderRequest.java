package com.marketing.generator.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Data
@Schema(description = "B6 订阅订单创建")
public class SubscriptionOrderRequest {

    @NotNull(message = "工作空间ID不能为空")
    private Long workspaceId;

    @NotBlank(message = "套餐编码不能为空")
    @Schema(description = "套餐编码", example = "pro")
    private String planCode;

    @NotBlank(message = "订单类型不能为空")
    @Schema(description = "订单类型: subscribe(新购)/renew(续费)/seats(席位增购)", example = "subscribe")
    private String orderType;

    @Schema(description = "订阅周期(月)，默认1", example = "1")
    private Integer months;

    @Schema(description = "席位数（新购/增购时必填），默认1", example = "1")
    private Integer seats;
}
