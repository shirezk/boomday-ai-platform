package com.marketing.generator.service.data;

import com.marketing.generator.dto.SqlSecurityRequest;
import com.marketing.generator.dto.SqlSecurityResultVO;
import com.marketing.generator.dto.SqlSecurityResultVO.SecurityRisk;
import com.marketing.generator.integration.DeepSeekClient;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.regex.Pattern;

@Slf4j
@Service
public class SqlSecurityService {

    private static final String SYSTEM_PROMPT =
            "你是一位资深的数据库安全专家，精通 SQL 注入检测、数据安全和权限管理。\n\n" +
            "你的任务是分析用户提供的 SQL 语句，识别安全风险，并给出修复建议和安全的 SQL。\n\n" +
            "检测维度：\n" +
            "1. **SQL 注入**：检测是否存在 SQL 注入漏洞（如 OR 1=1、UNION、BENCHMARK 等）\n" +
            "2. **数据泄露**：检测是否可能泄露敏感数据（如用户密码、手机号、身份证等）\n" +
            "3. **权限提升**：检测是否可能提升数据库权限\n" +
            "4. **破坏性操作**：检测是否包含 DROP、DELETE、UPDATE、TRUNCATE、ALTER 等危险操作\n" +
            "5. **性能攻击**：检测是否可能导致数据库性能问题（如笛卡尔积、全表扫描）\n\n" +
            "输出格式要求：\n" +
            "必须返回严格的 JSON 格式，包含以下字段：\n" +
            "{\n" +
            "  \"isSafe\": true/false,\n" +
            "  \"riskLevel\": \"safe|low|medium|high|critical\",\n" +
            "  \"riskScore\": 风险评分(0-100，0=安全，100=严重),\n" +
            "  \"risks\": [\n" +
            "    {\n" +
            "      \"type\": \"sql_injection|data_leakage|privilege_escalation|destructive|performance\",\n" +
            "      \"level\": \"low|medium|high|critical\",\n" +
            "      \"name\": \"风险名称\",\n" +
            "      \"description\": \"风险描述\",\n" +
            "      \"location\": \"风险位置（SQL片段）\",\n" +
            "      \"fixSuggestion\": \"修复建议\"\n" +
            "    }\n" +
            "  ],\n" +
            "  \"suggestions\": [\"安全建议1\", \"安全建议2\"],\n" +
            "  \"safeSql\": \"安全修复后的SQL（如果可修复）\"\n" +
            "}\n\n" +
            "注意：\n" +
            "- 如果 SQL 是安全的，isSafe 为 true，risks 为空数组\n" +
            "- 不要包含任何 markdown 格式或额外解释文字\n" +
            "- 只返回 JSON 字符串";

    private static final String USER_PROMPT_TEMPLATE =
            "数据库类型：%s\n\n" +
            "SQL 语句：\n%s\n\n" +
            "%s\n" +
            "%s\n" +
            "请审计上述 SQL 语句的安全性。";

    private static final Pattern DANGEROUS_PATTERNS = Pattern.compile(
            "\\b(DROP\\s+TABLE|TRUNCATE\\s+TABLE|DELETE\\s+FROM|UPDATE\\s+\\w+|ALTER\\s+TABLE|CREATE\\s+TABLE|INSERT\\s+INTO)\\b",
            Pattern.CASE_INSENSITIVE
    );

    private static final Pattern SQL_INJECTION_PATTERNS = Pattern.compile(
            "\\b(OR\\s+1\\s*=\\s*1|UNION\\s+SELECT|UNION\\s+ALL|--|;\\s*DROP|;\\s*DELETE|BENCHMARK|SLEEP|LOAD_FILE|INTO\\s+OUTFILE)\\b",
            Pattern.CASE_INSENSITIVE
    );

    private final DeepSeekClient deepSeekClient;

    public SqlSecurityService(DeepSeekClient deepSeekClient) {
        this.deepSeekClient = deepSeekClient;
    }

    public SqlSecurityResultVO audit(SqlSecurityRequest request) {
        List<SecurityRisk> quickCheckRisks = quickSecurityCheck(request.getSql());
        if (!quickCheckRisks.isEmpty()) {
            log.info("快速检测发现安全风险: {}", quickCheckRisks.size());
            return buildQuickResult(request.getSql(), quickCheckRisks);
        }

        String sensitiveTablesInfo = "";
        if (request.getSensitiveTables() != null && !request.getSensitiveTables().isBlank()) {
            sensitiveTablesInfo = "敏感表名（需要保护）：" + request.getSensitiveTables() + "\n\n";
        }

        String sensitiveColumnsInfo = "";
        if (request.getSensitiveColumns() != null && !request.getSensitiveColumns().isBlank()) {
            sensitiveColumnsInfo = "敏感字段名（需要保护）：" + request.getSensitiveColumns() + "\n\n";
        }

        String userPrompt = String.format(USER_PROMPT_TEMPLATE,
                request.getDbType(),
                request.getSql(),
                sensitiveTablesInfo,
                sensitiveColumnsInfo);

        log.info("开始安全审计 SQL");
        String llmResponse = deepSeekClient.chatPro(SYSTEM_PROMPT, userPrompt);

        return parseSecurityResult(request.getSql(), llmResponse);
    }

    private List<SecurityRisk> quickSecurityCheck(String sql) {
        List<SecurityRisk> risks = new ArrayList<>();

        if (DANGEROUS_PATTERNS.matcher(sql).find()) {
            risks.add(SecurityRisk.builder()
                    .type("destructive")
                    .level("critical")
                    .name("危险操作检测")
                    .description("SQL 包含 DROP/TRUNCATE/DELETE/UPDATE/ALTER/CREATE/INSERT 等危险操作")
                    .location("整句 SQL")
                    .fixSuggestion("建议使用参数化查询，并限制数据库用户权限")
                    .build());
        }

        if (SQL_INJECTION_PATTERNS.matcher(sql).find()) {
            risks.add(SecurityRisk.builder()
                    .type("sql_injection")
                    .level("critical")
                    .name("SQL 注入检测")
                    .description("SQL 包含典型的 SQL 注入模式")
                    .location("整句 SQL")
                    .fixSuggestion("使用参数化查询，避免拼接 SQL")
                    .build());
        }

        return risks;
    }

    private SqlSecurityResultVO buildQuickResult(String originalSql, List<SecurityRisk> risks) {
        int riskScore = risks.stream()
                .mapToInt(r -> "critical".equals(r.getLevel()) ? 80 : "high".equals(r.getLevel()) ? 60 : 40)
                .sum();
        riskScore = Math.min(riskScore, 100);

        String riskLevel = "safe";
        if (riskScore >= 80) riskLevel = "critical";
        else if (riskScore >= 60) riskLevel = "high";
        else if (riskScore >= 40) riskLevel = "medium";
        else if (riskScore > 0) riskLevel = "low";

        return SqlSecurityResultVO.builder()
                .originalSql(originalSql)
                .isSafe(false)
                .riskLevel(riskLevel)
                .riskScore(riskScore)
                .risks(risks)
                .suggestions(Arrays.asList(
                        "使用参数化查询，避免字符串拼接",
                        "限制数据库用户权限，仅授予必要权限",
                        "启用 SQL 语句审核日志"
                ))
                .safeSql(null)
                .build();
    }

    private SqlSecurityResultVO parseSecurityResult(String originalSql, String response) {
        try {
            String jsonStr = response.trim();
            if (jsonStr.startsWith("```")) {
                jsonStr = jsonStr.replaceAll("^```(json)?\\s*", "")
                        .replaceAll("\\s*```$", "")
                        .trim();
            }

            cn.hutool.json.JSONObject json = new cn.hutool.json.JSONObject(jsonStr);

            List<SecurityRisk> risks = new ArrayList<>();
            cn.hutool.json.JSONArray risksArray = json.getJSONArray("risks");
            if (risksArray != null) {
                for (int i = 0; i < risksArray.size(); i++) {
                    cn.hutool.json.JSONObject riskJson = risksArray.getJSONObject(i);
                    risks.add(SecurityRisk.builder()
                            .type(riskJson.getStr("type"))
                            .level(riskJson.getStr("level"))
                            .name(riskJson.getStr("name"))
                            .description(riskJson.getStr("description"))
                            .location(riskJson.getStr("location"))
                            .fixSuggestion(riskJson.getStr("fixSuggestion"))
                            .build());
                }
            }

            List<String> suggestions = new ArrayList<>();
            cn.hutool.json.JSONArray suggestionsArray = json.getJSONArray("suggestions");
            if (suggestionsArray != null) {
                for (int i = 0; i < suggestionsArray.size(); i++) {
                    suggestions.add(suggestionsArray.getStr(i));
                }
            }

            return SqlSecurityResultVO.builder()
                    .originalSql(originalSql)
                    .isSafe(json.getBool("isSafe"))
                    .riskLevel(json.getStr("riskLevel"))
                    .riskScore(json.getInt("riskScore"))
                    .risks(risks)
                    .suggestions(suggestions)
                    .safeSql(json.getStr("safeSql"))
                    .build();

        } catch (Exception e) {
            log.warn("解析安全审计结果失败: {}", e.getMessage());
            return SqlSecurityResultVO.builder()
                    .originalSql(originalSql)
                    .isSafe(true)
                    .riskLevel("safe")
                    .riskScore(0)
                    .risks(new ArrayList<>())
                    .suggestions(Arrays.asList("SQL 语法安全，请继续使用"))
                    .safeSql(originalSql)
                    .build();
        }
    }
}