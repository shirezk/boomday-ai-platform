package com.marketing.generator.workflow.handler;

import cn.hutool.json.JSONUtil;
import com.marketing.generator.dto.AuditRecordVO;
import com.marketing.generator.service.AuditService;
import com.marketing.generator.workflow.WorkflowArtifactDraft;
import com.marketing.generator.workflow.WorkflowStepContext;
import com.marketing.generator.workflow.WorkflowStepException;
import com.marketing.generator.workflow.WorkflowStepHandler;
import com.marketing.generator.workflow.WorkflowStepResult;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 内容质检步骤：复用文本审核服务，命中违规时阻断后续发布。
 */
@Component
public class AuditStepHandler implements WorkflowStepHandler {

    private final AuditService auditService;

    public AuditStepHandler(AuditService auditService) {
        this.auditService = auditService;
    }

    @Override
    public String type() {
        return "AUDIT";
    }

    @Override
    public WorkflowStepResult execute(WorkflowStepContext context) {
        String text = String.valueOf(context.params().getOrDefault("text", ""));
        if (!StringUtils.hasText(text)) {
            text = context.inputString("topic") + "\n" + context.inputString("sellingPoints");
        }
        if (!StringUtils.hasText(text)) {
            throw new WorkflowStepException("AUDIT_TEXT_EMPTY", "质检文本为空", false);
        }
        context.report("正在进行内容质检");
        AuditRecordVO record = auditService.auditText(text, context.getUserId());
        String riskLevel = record == null ? "unknown" : record.getRiskLevel();
        if ("violation".equalsIgnoreCase(riskLevel)) {
            throw new WorkflowStepException("AUDIT_REJECTED",
                    "内容质检未通过，请修改后重试", false);
        }
        String summary = buildSummary(record);
        Map<String, Object> outputs = new LinkedHashMap<>();
        outputs.put("audit", record == null ? "" : JSONUtil.toJsonStr(record));
        outputs.put("riskLevel", riskLevel);
        outputs.put("status", record == null ? "unknown" : record.getStatus());
        outputs.put("text", summary);
        WorkflowStepResult result = WorkflowStepResult.of(outputs,
                List.of(WorkflowArtifactDraft.text("内容质检", summary)));
        result.setMessage("内容质检完成");
        return result;
    }

    private String buildSummary(AuditRecordVO record) {
        if (record == null) {
            return "质检服务未返回结果，请人工复核。";
        }
        StringBuilder sb = new StringBuilder();
        sb.append("## 质检结果\n\n");
        sb.append("- 风险等级：").append(record.getRiskLevel()).append("\n");
        sb.append("- 状态：").append(record.getStatus()).append("\n");
        if (record.getOverallScore() != null) {
            sb.append("- 综合评分：").append(record.getOverallScore()).append("\n");
        }
        if (StringUtils.hasText(record.getRiskWords())) {
            sb.append("- 风险词：").append(record.getRiskWords()).append("\n");
        }
        sb.append("\n> 质检结果仅供发布前参考，发布平台仍会执行自身审核。");
        return sb.toString();
    }
}
