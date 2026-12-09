package com.marketing.generator.dto;

import com.marketing.generator.entity.AuditRecord;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
@Schema(description = "审核记录视图")
public class AuditRecordVO {

    @Schema(description = "主键ID")
    private Long id;

    @Schema(description = "提交审核用户ID")
    private Long userId;

    @Schema(description = "审核类型: text/image")
    private String auditType;

    @Schema(description = "审核输入文本")
    private String inputContent;

    @Schema(description = "审核图像URL")
    private String inputImageUrl;

    @Schema(description = "风险等级: pass/suspicious/violation")
    private String riskLevel;

    @Schema(description = "综合风险评分(0-100)")
    private BigDecimal overallScore;

    @Schema(description = "各维度分数(JSON字符串)")
    private String dimensions;

    @Schema(description = "风险词列表(JSON字符串)")
    private String riskWords;

    @Schema(description = "OCR提取文本")
    private String ocrText;

    @Schema(description = "状态: auto_passed/auto_violation/pending_review/review_passed/review_violated/false_alarm")
    private String status;

    @Schema(description = "复核人ID")
    private Long reviewerId;

    @Schema(description = "复核时间")
    private LocalDateTime reviewTime;

    @Schema(description = "复核备注")
    private String reviewRemark;

    @Schema(description = "创建时间")
    private LocalDateTime createTime;

    @Schema(description = "更新时间")
    private LocalDateTime updateTime;

    public static AuditRecordVO from(AuditRecord entity) {
        AuditRecordVO vo = new AuditRecordVO();
        vo.setId(entity.getId());
        vo.setUserId(entity.getUserId());
        vo.setAuditType(entity.getAuditType());
        vo.setInputContent(entity.getInputContent());
        vo.setInputImageUrl(entity.getInputImageUrl());
        vo.setRiskLevel(entity.getRiskLevel());
        vo.setOverallScore(entity.getOverallScore());
        vo.setDimensions(entity.getDimensions());
        vo.setRiskWords(entity.getRiskWords());
        vo.setOcrText(entity.getOcrText());
        vo.setStatus(entity.getStatus());
        vo.setReviewerId(entity.getReviewerId());
        vo.setReviewTime(entity.getReviewTime());
        vo.setReviewRemark(entity.getReviewRemark());
        vo.setCreateTime(entity.getCreateTime());
        vo.setUpdateTime(entity.getUpdateTime());
        return vo;
    }
}
