package com.marketing.generator.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("workspace")
@Schema(description = "工作空间")
public class Workspace {

    @TableId(type = IdType.AUTO)
    private Long id;

    @Schema(description = "空间名称")
    private String name;

    @Schema(description = "所属用户")
    private Long ownerUserId;

    @Schema(description = "套餐编码")
    private String plan;

    @Schema(description = "席位数上限")
    private Integer seatLimit;

    @Schema(description = "1启用 0停用")
    private Integer status;

    @Schema(description = "月度预算(元)")
    private java.math.BigDecimal monthlyBudget;

    @Schema(description = "最近一次预算告警时间")
    private LocalDateTime budgetAlertedAt;

    @Schema(description = "B4 最近一次存储配额告警时间")
    private LocalDateTime storageQuotaAlertedAt;

    private LocalDateTime createdAt;

    private LocalDateTime updatedAt;
}
