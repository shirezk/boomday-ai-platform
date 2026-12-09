package com.marketing.generator.service.data;

import com.marketing.generator.dto.SqlOptimizeRequest;
import com.marketing.generator.dto.SqlOptimizeResultVO;
import com.marketing.generator.dto.SqlOptimizeResultVO.IndexSuggestion;
import com.marketing.generator.dto.SqlOptimizeResultVO.OptimizationTip;
import com.marketing.generator.integration.DeepSeekClient;
import com.marketing.generator.integration.DeepSeekClient;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Slf4j
@Service
public class SqlOptimizeService {

    private static final String SYSTEM_PROMPT =
            "你是一位资深的数据库性能优化专家，精通 MySQL、PostgreSQL、Oracle 和 SQL Server。\n\n" +
            "你的任务是分析用户提供的 SQL 语句，识别性能问题，并给出优化建议和优化后的 SQL。\n\n" +
            "分析维度：\n" +
            "1. **索引优化**：检查 WHERE、JOIN、ORDER BY、GROUP BY 子句中是否缺少索引\n" +
            "2. **查询重写**：识别可以重写的低效写法（如子查询改 JOIN、IN 改 EXISTS 等）\n" +
            "3. **数据结构**：识别不合理的数据结构设计\n" +
            "4. **执行计划**：分析可能的执行计划问题\n" +
            "5. **分页优化**：检查分页查询是否高效\n\n" +
            "输出格式要求：\n" +
            "必须返回严格的 JSON 格式，包含以下字段：\n" +
            "{\n" +
            "  \"optimizedSql\": \"优化后的SQL语句\",\n" +
            "  \"performanceImprovementPercent\": 预估性能提升百分比(0-100),\n" +
            "  \"executionPlanAnalysis\": \"执行计划分析\",\n" +
            "  \"tips\": [\n" +
            "    {\n" +
            "      \"type\": \"index|rewrite|structure|other\",\n" +
            "      \"level\": \"high|medium|low\",\n" +
            "      \"title\": \"建议标题\",\n" +
            "      \"description\": \"详细说明\",\n" +
            "      \"before\": \"优化前代码\",\n" +
            "      \"after\": \"优化后代码\"\n" +
            "    }\n" +
            "  ],\n" +
            "  \"indexSuggestions\": [\n" +
            "    {\n" +
            "      \"tableName\": \"表名\",\n" +
            "      \"columns\": \"索引列（逗号分隔）\",\n" +
            "      \"indexType\": \"BTREE|HASH|FULLTEXT\",\n" +
            "      \"reason\": \"建议理由\",\n" +
            "      \"createIndexSql\": \"CREATE INDEX 语句\"\n" +
            "    }\n" +
            "  ]\n" +
            "}\n\n" +
            "注意：\n" +
            "- 如果 SQL 已经是最优的，optimizedSql 应返回原 SQL，tips 和 indexSuggestions 为空数组\n" +
            "- 不要包含任何 markdown 格式或额外解释文字\n" +
            "- 只返回 JSON 字符串";

    private static final String USER_PROMPT_TEMPLATE =
            "数据库类型：%s\n\n" +
            "原始 SQL：\n%s\n\n" +
            "%s\n" +
            "请分析并优化上述 SQL 语句。";

    private final DeepSeekClient deepSeekClient;

    public SqlOptimizeService(DeepSeekClient deepSeekClient) {
        this.deepSeekClient = deepSeekClient;
    }

    public SqlOptimizeResultVO optimize(SqlOptimizeRequest request) {
        String schemaInfo = "";
        if (request.getTableSchema() != null && !request.getTableSchema().isBlank()) {
            schemaInfo = "表结构信息（用于更精准优化）：\n" + request.getTableSchema() + "\n\n";
        }

        String userPrompt = String.format(USER_PROMPT_TEMPLATE,
                request.getDbType(),
                request.getSql(),
                schemaInfo);

        log.info("开始优化 SQL，类型：{}", request.getDbType());
        String llmResponse = deepSeekClient.chatPro(SYSTEM_PROMPT, userPrompt);

        return parseOptimizationResult(request.getSql(), llmResponse);
    }

    private SqlOptimizeResultVO parseOptimizationResult(String originalSql, String response) {
        try {
            String jsonStr = response.trim();
            if (jsonStr.startsWith("```")) {
                jsonStr = jsonStr.replaceAll("^```(json)?\\s*", "")
                        .replaceAll("\\s*```$", "")
                        .trim();
            }

            cn.hutool.json.JSONObject json = new cn.hutool.json.JSONObject(jsonStr);

            List<OptimizationTip> tips = new ArrayList<>();
            cn.hutool.json.JSONArray tipsArray = json.getJSONArray("tips");
            if (tipsArray != null) {
                for (int i = 0; i < tipsArray.size(); i++) {
                    cn.hutool.json.JSONObject tipJson = tipsArray.getJSONObject(i);
                    tips.add(OptimizationTip.builder()
                            .type(tipJson.getStr("type"))
                            .level(tipJson.getStr("level"))
                            .title(tipJson.getStr("title"))
                            .description(tipJson.getStr("description"))
                            .before(tipJson.getStr("before"))
                            .after(tipJson.getStr("after"))
                            .build());
                }
            }

            List<IndexSuggestion> indexSuggestions = new ArrayList<>();
            cn.hutool.json.JSONArray indexArray = json.getJSONArray("indexSuggestions");
            if (indexArray != null) {
                for (int i = 0; i < indexArray.size(); i++) {
                    cn.hutool.json.JSONObject idxJson = indexArray.getJSONObject(i);
                    indexSuggestions.add(IndexSuggestion.builder()
                            .tableName(idxJson.getStr("tableName"))
                            .columns(idxJson.getStr("columns"))
                            .indexType(idxJson.getStr("indexType"))
                            .reason(idxJson.getStr("reason"))
                            .createIndexSql(idxJson.getStr("createIndexSql"))
                            .build());
                }
            }

            return SqlOptimizeResultVO.builder()
                    .originalSql(originalSql)
                    .optimizedSql(json.getStr("optimizedSql"))
                    .performanceImprovementPercent(json.getInt("performanceImprovementPercent"))
                    .executionPlanAnalysis(json.getStr("executionPlanAnalysis"))
                    .tips(tips)
                    .indexSuggestions(indexSuggestions)
                    .build();

        } catch (Exception e) {
            log.warn("解析 SQL 优化结果失败，使用简单解析: {}", e.getMessage());
            return parseSimpleResult(originalSql, response);
        }
    }

    private SqlOptimizeResultVO parseSimpleResult(String originalSql, String response) {
        List<OptimizationTip> tips = new ArrayList<>();

        Pattern pattern = Pattern.compile("【(.+?)】(.+?)(?=\\n【|\\Z)", Pattern.DOTALL);
        Matcher matcher = pattern.matcher(response);
        while (matcher.find()) {
            tips.add(OptimizationTip.builder()
                    .type("other")
                    .level("medium")
                    .title(matcher.group(1))
                    .description(matcher.group(2).trim())
                    .build());
        }

        return SqlOptimizeResultVO.builder()
                .originalSql(originalSql)
                .optimizedSql(originalSql)
                .performanceImprovementPercent(0)
                .executionPlanAnalysis(response)
                .tips(tips)
                .indexSuggestions(new ArrayList<>())
                .build();
    }
}