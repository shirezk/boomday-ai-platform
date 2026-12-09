package com.marketing.generator.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("credit_orders")
@Schema(description = "充值/会员订单")
public class CreditOrder {

    @TableId(type = IdType.AUTO)
    @Schema(description = "主键ID")
    private Long id;

    @Schema(description = "订单号(CR+时间戳+随机数)")
    private String orderNo;

    @Schema(description = "用户ID")
    private Long userId;

    private Long workspaceId;

    private Integer seatCount;

    @Schema(description = "套餐类型: recharge=充值 membership=会员")
    private String planType;

    @Schema(description = "套餐ID")
    private Long planId;

    @Schema(description = "套餐名称(冗余)")
    private String planName;

    @Schema(description = "积分数量")
    private Integer credits;

    @Schema(description = "支付金额(元)")
    private Double amount;

    @Schema(description = "支付方式(模拟支付)")
    private String payMethod;

    @Schema(description = "状态: pending/paid/cancelled/refunded")
    private String status;

    @Schema(description = "B6 订单类型: recharge/membership/subscription_new/subscription_renew/subscription_seats")
    private String orderType;

    @Schema(description = "B6 订阅周期(月)")
    private Integer periodMonths;

    @Schema(description = "B6 订阅目标套餐编码")
    private String targetPlanCode;

    @Schema(description = "支付时间")
    private LocalDateTime paidAt;

    @Schema(description = "会员到期时间(会员订单)")
    private LocalDateTime expireAt;

    @Schema(description = "创建时间")
    private LocalDateTime createTime;

    @Schema(description = "更新时间")
    private LocalDateTime updateTime;
}
