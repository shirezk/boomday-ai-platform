package com.marketing.generator.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
@TableName("plan")
@Schema(description = "套餐")
public class Plan {

    @TableId(type = IdType.AUTO)
    private Long id;

    private String code;

    private String name;

    private BigDecimal monthlyPrice;

    private Integer includedPoints;

    private Integer seatLimit;

    private String features;

    private Integer status;

    private LocalDateTime createdAt;

    private LocalDateTime updatedAt;
}
