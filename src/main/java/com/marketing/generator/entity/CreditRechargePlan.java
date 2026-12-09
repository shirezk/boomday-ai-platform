package com.marketing.generator.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("credit_recharge_plans")
@Schema(description = "积分充值套餐")
public class CreditRechargePlan {

    @TableId(type = IdType.AUTO)
    @Schema(description = "主键ID")
    private Long id;

    @Schema(description = "套餐名称")
    private String name;

    @Schema(description = "积分数量")
    private Integer credits;

    @Schema(description = "赠送积分")
    private Integer bonus;

    @Schema(description = "价格(元)")
    private Double price;

    @Schema(description = "排序(升序)")
    private Integer sortOrder;

    @Schema(description = "是否启用: 1启用 0禁用")
    private Integer enabled;

    @Schema(description = "创建时间")
    private LocalDateTime createTime;

    @Schema(description = "更新时间")
    private LocalDateTime updateTime;
}
