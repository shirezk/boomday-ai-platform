package com.marketing.generator.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

@Data
@Schema(description = "订单分页查询")
public class OrderPageQuery {

    @Schema(description = "页码", example = "1")
    private Long current = 1L;

    @Schema(description = "每页条数", example = "10")
    private Long size = 10L;

    @Schema(description = "用户ID(可选)")
    private Long userId;

    @Schema(description = "套餐类型(可选): recharge/membership")
    private String planType;

    @Schema(description = "状态(可选): pending/paid/cancelled/refunded")
    private String status;
}
