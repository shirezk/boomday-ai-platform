package com.marketing.generator.service.content;

import com.marketing.generator.dto.ContentOptimizeResultVO;
import com.marketing.generator.engine.PromptPolicy;
import com.marketing.generator.integration.DeepSeekClient;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;

@Slf4j
@Service
public class ContentOptimizeService {

    private static final String SYSTEM_PROMPT =
            "你是一位资深的内容排版和文案优化专家，擅长提升文本的可读性与表达效果。\n\n" +
            "你的任务是根据用户选择的目标，只做一类优化，不要同时重写所有维度。\n" +
            "可选目标：\n" +
            "- structure：调整标题层级、段落分隔与列表结构\n" +
            "- formatting：优化换行、缩进与重点突出\n" +
            "- copywriting：润色语言表达，保留事实与数字\n" +
            "- seo：优化标题与关键词布局，不改变原意\n" +
            "若未指定目标，优先做 structure，再做必要的 formatting。\n" +
            "要求：优化后的内容保留原文事实、数字与结论；optimizations 必须给出修改前后片段，说明为什么改。\n" +
            PromptPolicy.JSON_ONLY + "\n" +
            "{\n" +
            "  \"originalContent\": \"原始内容\",\n" +
            "  \"optimizedContent\": \"优化后的内容(Markdown格式)\",\n" +
            "  \"summary\": \"优化摘要\",\n" +
            "  \"optimizations\": [\n" +
            "    {\n" +
            "      \"type\": \"structure|formatting|copywriting|seo\",\n" +
            "      \"title\": \"优化项标题\",\n" +
            "      \"description\": \"详细说明\",\n" +
            "      \"before\": \"优化前片段\",\n" +
            "      \"after\": \"优化后片段\"\n" +
            "    }\n" +
            "  ],\n" +
            "  \"readabilityScore\": 0,\n" +
            "  \"suggestions\": [\"建议1\"]\n" +
            "}";

    private static final String USER_PROMPT_TEMPLATE =
            "内容类型：%s\n\n" +
            "优化目标：%s\n\n" +
            "原始内容：\n%s\n\n" +
            "%s\n" +
            "请按指定目标优化上述内容。";

    private final DeepSeekClient deepSeekClient;

    public ContentOptimizeService(DeepSeekClient deepSeekClient) {
        this.deepSeekClient = deepSeekClient;
    }

    public ContentOptimizeResultVO optimize(String content, String contentType) {
        return optimize(content, contentType, null);
    }

    public ContentOptimizeResultVO optimize(String content, String contentType, String goal) {
        String additionalInfo = "";
        if (contentType != null && !contentType.isBlank()) {
            additionalInfo = "内容类型说明：" + contentType + "\n\n";
        }
        String optimizationGoal = goal == null || goal.isBlank() ? "structure" : goal.trim();

        String userPrompt = String.format(USER_PROMPT_TEMPLATE,
                contentType != null ? contentType : "通用文本",
                optimizationGoal,
                content,
                additionalInfo);

        log.info("开始优化内容，类型：{}，目标：{}", contentType, optimizationGoal);
        String llmResponse = deepSeekClient.chatPro(SYSTEM_PROMPT, userPrompt);

        return parseOptimizationResult(content, llmResponse);
    }

    private ContentOptimizeResultVO parseOptimizationResult(String originalContent, String response) {
        try {
            String jsonStr = response.trim();
            if (jsonStr.startsWith("```")) {
                jsonStr = jsonStr.replaceAll("^```(json)?\\s*", "")
                        .replaceAll("\\s*```$", "")
                        .trim();
            }

            cn.hutool.json.JSONObject json = new cn.hutool.json.JSONObject(jsonStr);

            List<ContentOptimizeResultVO.Optimization> optimizations = new ArrayList<>();
            cn.hutool.json.JSONArray optsArray = json.getJSONArray("optimizations");
            if (optsArray != null) {
                for (int i = 0; i < optsArray.size(); i++) {
                    cn.hutool.json.JSONObject optJson = optsArray.getJSONObject(i);
                    optimizations.add(ContentOptimizeResultVO.Optimization.builder()
                            .type(optJson.getStr("type"))
                            .title(optJson.getStr("title"))
                            .description(optJson.getStr("description"))
                            .before(optJson.getStr("before"))
                            .after(optJson.getStr("after"))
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

            return ContentOptimizeResultVO.builder()
                    .originalContent(originalContent)
                    .optimizedContent(json.getStr("optimizedContent"))
                    .summary(json.getStr("summary"))
                    .optimizations(optimizations)
                    .readabilityScore(json.getInt("readabilityScore"))
                    .suggestions(suggestions)
                    .build();

        } catch (Exception e) {
            log.warn("解析内容优化结果失败: {}", e.getMessage());
            return ContentOptimizeResultVO.builder()
                    .originalContent(originalContent)
                    .optimizedContent(response)
                    .summary("解析失败，直接返回原始优化结果")
                    .optimizations(new ArrayList<>())
                    .readabilityScore(0)
                    .suggestions(List.of("优化解析失败，请重试"))
                    .build();
        }
    }
}