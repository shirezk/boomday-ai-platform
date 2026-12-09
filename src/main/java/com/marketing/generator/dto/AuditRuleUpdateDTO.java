package com.marketing.generator.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;

@Data
@Schema(description = "审核规则更新请求")
public class AuditRuleUpdateDTO {

    @Schema(description = "规则名称")
    private String name;

    @Schema(description = "审核类型: text/image(仅新增时必填)")
    private String auditType;

    @Schema(description = "维度: politics/porn/violence/ad/abuse(仅新增时必填)")
    private String dimension;

    @Schema(description = "通过阈值(分数 < 该值视为通过)")
    private BigDecimal thresholdPass;

    @Schema(description = "可疑阈值")
    private BigDecimal thresholdSuspicious;

    @Schema(description = "违规阈值")
    private BigDecimal thresholdViolation;

    @Schema(description = "处置策略: auto_pass/auto_violate/manual_review")
    private String action;

    @Schema(description = "是否启用: 1启用 0禁用")
    private Integer enabled;
}
