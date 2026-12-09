package com.marketing.generator.controller.user;

import cn.hutool.json.JSONArray;
import cn.hutool.json.JSONObject;
import cn.hutool.json.JSONUtil;
import com.marketing.generator.common.BusinessException;
import com.marketing.generator.common.Result;
import com.marketing.generator.common.SecurityUtil;
import com.marketing.generator.dto.GenerateResult;
import com.marketing.generator.dto.SecurityAuditRequest;
import com.marketing.generator.dto.SecurityAuditResultVO;
import com.marketing.generator.engine.PromptPolicy;
import com.marketing.generator.integration.DeepSeekClient;
import com.marketing.generator.service.FeaturePointsService;
import com.marketing.generator.service.GenTaskService;
import com.marketing.generator.service.PointsService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.extern.slf4j.Slf4j;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.ArrayList;
import java.util.List;

@Slf4j
@Tag(name = "AI安全审计助手")
@SecurityRequirement(name = "Bearer JWT")
@RestController
@RequestMapping("/api/security")
public class SecurityAuditController {

    private static final String MODULE = "security";

    private final DeepSeekClient deepSeekClient;
    private final PointsService pointsService;
    private final FeaturePointsService featurePointsService;
    private final GenTaskService genTaskService;

    public SecurityAuditController(DeepSeekClient deepSeekClient, PointsService pointsService,
                                   FeaturePointsService featurePointsService,
                                   GenTaskService genTaskService) {
        this.deepSeekClient = deepSeekClient;
        this.pointsService = pointsService;
        this.featurePointsService = featurePointsService;
        this.genTaskService = genTaskService;
    }

    @Operation(summary = "代码安全审计", description = "对代码进行安全审计，检测SQL注入、XSS、敏感信息泄露等安全漏洞")
    @PostMapping("/audit")
    public Result<SecurityAuditResultVO> auditCode(@RequestBody SecurityAuditRequest req) {
        Long userId = requireUserId();
        if (req.getCode() == null || req.getCode().isBlank()) {
            throw new BusinessException(400, "code不能为空");
        }

        String language = req.getLanguage() != null ? req.getLanguage() : "java";

        String featureCode = "security_audit";
        int cost = featurePointsService.getCost(featureCode);
        pointsService.deduct(userId, cost, null, DeepSeekClient.MODEL_PRO,
                "代码安全审计: " + truncate(req.getCode(), 50), MODULE);
        Long taskId = genTaskService.createTask(userId, "security", "code_audit", featureCode, "代码安全审计");

        String system = "你是一位资深的代码安全专家。请对用户提供的代码进行全面的安全审计。\n" +
                "检测维度：\n" +
                "1. SQL注入漏洞\n" +
                "2. XSS跨站脚本攻击\n" +
                "3. 敏感信息泄露（密码、密钥、token等）\n" +
                "4. 越权访问\n" +
                "5. CSRF攻击\n" +
                "6. 命令注入\n" +
                "7. 文件上传漏洞\n" +
                "8. 不安全的加密算法\n" +
                "9. 输入验证缺失\n" +
                "10. 其他安全风险\n\n" +
                "每条风险必须给出 CWE 编号、OWASP 分类、置信度与证据（命中的代码片段）；"
                + "无法确认时降低置信度并说明误报可能。\n" +
                PromptPolicy.JSON_ONLY + "\n" +
                "{\n" +
                "  \"safe\": true,\n" +
                "  \"riskLevel\": \"safe|low|medium|high|critical\",\n" +
                "  \"riskScore\": 0,\n" +
                "  \"risks\": [\n" +
                "    {\"type\": \"sql_injection|xss|data_leakage|privilege_escalation|csrf|command_injection|file_upload|crypto|input_validation|other\",\n" +
                "     \"title\": \"风险标题\", \"description\": \"风险描述\",\n" +
                "     \"severity\": \"low|medium|high|critical\", \"location\": \"代码位置\",\n" +
                "     \"cwe\": \"CWE-89\", \"owasp\": \"A03:2021 Injection\",\n" +
                "     \"confidence\": \"high|medium|low\", \"evidence\": \"命中的代码片段\"}\n" +
                "  ],\n" +
                "  \"suggestions\": [\n" +
                "    {\"type\": \"修复类型\", \"description\": \"修复描述\",\n" +
                "     \"beforeCode\": \"修复前代码\", \"afterCode\": \"修复后代码\",\n" +
                "     \"explanation\": \"修复说明\"}\n" +
                "  ],\n" +
                "  \"summary\": \"审计总结\"\n" +
                "}";

        String user = "编程语言：" + language + "\n代码：\n" + req.getCode();

        String content = chatOrThrow(system, user, "代码安全审计", true);
        genTaskService.markSuccess(taskId, GenerateResult.builder().content(content).build());
        return Result.success(parseAuditResult(content));
    }

    private SecurityAuditResultVO parseAuditResult(String content) {
        try {
            JSONObject json = JSONUtil.parseObj(content);
            List<SecurityAuditResultVO.RiskItem> risks = new ArrayList<>();
            JSONArray risksArray = json.getJSONArray("risks");
            if (risksArray != null) {
                for (Object obj : risksArray) {
                    JSONObject risk = JSONUtil.parseObj(obj);
                    risks.add(SecurityAuditResultVO.RiskItem.builder()
                            .type(risk.getStr("type"))
                            .title(risk.getStr("title"))
                            .description(risk.getStr("description"))
                            .severity(risk.getStr("severity", "medium"))
                            .location(risk.getStr("location", ""))
                            .cwe(risk.getStr("cwe", ""))
                            .owasp(risk.getStr("owasp", ""))
                            .confidence(risk.getStr("confidence", "medium"))
                            .evidence(risk.getStr("evidence", ""))
                            .build());
                }
            }

            List<SecurityAuditResultVO.FixSuggestion> suggestions = new ArrayList<>();
            JSONArray suggestionsArray = json.getJSONArray("suggestions");
            if (suggestionsArray != null) {
                for (Object obj : suggestionsArray) {
                    JSONObject sug = JSONUtil.parseObj(obj);
                    suggestions.add(SecurityAuditResultVO.FixSuggestion.builder()
                            .type(sug.getStr("type"))
                            .description(sug.getStr("description"))
                            .beforeCode(sug.getStr("beforeCode", ""))
                            .afterCode(sug.getStr("afterCode", ""))
                            .explanation(sug.getStr("explanation", ""))
                            .build());
                }
            }

            return SecurityAuditResultVO.builder()
                    .safe(json.getBool("safe", true))
                    .riskLevel(json.getStr("riskLevel", "safe"))
                    .riskScore(json.getInt("riskScore", 0))
                    .risks(risks)
                    .suggestions(suggestions)
                    .summary(json.getStr("summary", ""))
                    .build();
        } catch (Exception e) {
            log.warn("解析安全审计结果失败，返回默认: {}", e.getMessage());
            return SecurityAuditResultVO.builder()
                    .safe(true)
                    .riskLevel("safe")
                    .riskScore(0)
                    .risks(new ArrayList<>())
                    .suggestions(new ArrayList<>())
                    .summary(content)
                    .build();
        }
    }

    private Long requireUserId() {
        Long userId = SecurityUtil.currentUserId();
        if (userId == null) {
            throw new BusinessException(401, "请先登录");
        }
        return userId;
    }

    private String chatOrThrow(String system, String user, String action, boolean usePro) {
        try {
            return usePro ? deepSeekClient.chatPro(system, user) : deepSeekClient.chatFlash(system, user);
        } catch (Exception e) {
            log.error("{}失败: {}", action, e.getMessage(), e);
            throw new BusinessException(500, action + "失败: " + e.getMessage());
        }
    }

    private String truncate(String str, int len) {
        if (str == null) return "";
        return str.length() > len ? str.substring(0, len) + "..." : str;
    }
}
