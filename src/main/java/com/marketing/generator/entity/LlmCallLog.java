package com.marketing.generator.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 模型调用日志，用于成本/成功率/延迟统计。
 */
@Data
@TableName("llm_call_log")
public class LlmCallLog {

    @TableId(type = IdType.AUTO)
    private Long id;

    private String modelCode;

    private String provider;

    private String modelName;

    private String scene;

    private Integer success;

    private Long elapsedMs;

    private Integer promptTokens;

    private Integer completionTokens;

    private Integer totalTokens;

    private BigDecimal costAmount;

    private String costCurrency;

    private String errorMsg;

    private LocalDateTime createdAt;
}
