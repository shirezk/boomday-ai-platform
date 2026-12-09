package com.marketing.generator.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("subscription")
@Schema(description = "工作空间订阅")
public class Subscription {

    @TableId(type = IdType.AUTO)
    private Long id;

    private Long workspaceId;

    private String planCode;

    private Integer seats;

    private String status;

    private LocalDateTime currentPeriodStart;

    private LocalDateTime currentPeriodEnd;

    private LocalDateTime createdAt;

    private LocalDateTime updatedAt;
}
