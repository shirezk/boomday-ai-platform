package com.marketing.generator.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("sys_points_log")
@Schema(description = "积分变动流水")
public class SysPointsLog {

    @TableId(type = IdType.AUTO)
    @Schema(description = "主键ID")
    private Long id;

    @Schema(description = "用户ID")
    private Long userId;

    @Schema(description = "变动金额(正=充值,负=消耗)")
    private Integer changeAmount;

    @Schema(description = "原始消耗金额(折扣前)")
    private Integer originalAmount;

    @Schema(description = "折扣系数(1.0=原价 0.8=8折)")
    private java.math.BigDecimal discount;

    @Schema(description = "变动后余额")
    private Integer balanceAfter;

    @Schema(description = "类型: recharge/consume")
    private String type;

    @Schema(description = "关联任务ID")
    private Long refTaskId;

    @Schema(description = "关联模型编码")
    private String refLlmModel;

    @Schema(description = "关联订单ID")
    private Long orderId;

    @Schema(description = "消耗所属模块")
    private String module;

    @Schema(description = "操作人")
    private Long createdBy;

    @Schema(description = "备注")
    private String remark;

    @Schema(description = "创建时间")
    private LocalDateTime createTime;
}
