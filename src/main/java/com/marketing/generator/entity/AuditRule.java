package com.marketing.generator.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
@TableName("audit_rules")
@Schema(description = "AI内容审核规则")
public class AuditRule {

    @TableId(type = IdType.AUTO)
    @Schema(description = "主键ID")
    private Long id;

    @Schema(description = "规则名称")
    private String name;

    @Schema(description = "审核类型: text/image")
    private String auditType;

    @Schema(description = "维度: politics/porn/violence/ad/abuse")
    private String dimension;

    @Schema(description = "通过阈值(分数 < 该值视为通过)")
    private BigDecimal thresholdPass;

    @Schema(description = "可疑阈值(通过阈值 ≤ 分数 < 该值视为可疑)")
    private BigDecimal thresholdSuspicious;

    @Schema(description = "违规阈值(分数 ≥ 该值视为违规)")
    private BigDecimal thresholdViolation;

    @Schema(description = "处置策略: auto_pass/auto_violate/manual_review")
    private String action;

    @Schema(description = "是否启用: 1启用 0禁用")
    private Integer enabled;

    @Schema(description = "创建时间")
    private LocalDateTime createTime;

    @Schema(description = "更新时间")
    private LocalDateTime updateTime;
}
