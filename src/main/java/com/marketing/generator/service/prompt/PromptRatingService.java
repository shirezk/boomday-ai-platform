package com.marketing.generator.service.prompt;

import com.marketing.generator.dto.PromptRatingResultVO;
import com.marketing.generator.dto.PromptRatingResultVO.DimensionScore;
import com.marketing.generator.engine.PromptPolicy;
import com.marketing.generator.entity.SysPrompt;
import com.marketing.generator.integration.DeepSeekClient;
import com.marketing.generator.mapper.SysPromptMapper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;

@Slf4j
@Service
public class PromptRatingService {

    private static final String SYSTEM_PROMPT =
            "你是一位资深 Prompt Engineering 专家，精通评估和优化各类 AI 提示词。\n\n" +
            "你的任务是评估用户提供的提示词质量，从 5 个维度打分并给出改进建议。\n\n" +
            "评分维度：\n" +
            "1. **清晰度 (clarity)**：提示词是否表达清晰、无歧义\n" +
            "2. **有效性 (effectiveness)**：提示词是否能引导 AI 产生高质量输出\n" +
            "3. **可复用性 (reusability)**：提示词是否可适用于不同场景和输入\n" +
            "4. **结构化 (structure)**：提示词是否有清晰的结构和逻辑层次\n" +
            "5. **完整性 (completeness)**：提示词是否包含了必要的约束、角色、输出格式等\n\n" +
            "评分锚点（每个维度通用）：\n" +
            "- 90-100：角色、任务、约束、输出格式齐全，有边界示例，可直接上线\n" +
            "- 75-89：主体完整，但缺少边界条件、失败处理或验收标准\n" +
            "- 60-74：能完成基本任务，但存在歧义、约束不足或格式不稳定\n" +
            "- 60 以下：角色或任务不清，输出不可控，需要重写\n\n" +
            "评分要求：\n" +
            "1. 每个维度的 comment 必须引用原文片段作为依据，并在 evidence 字段复述该片段。\n" +
            "2. suggestions 必须指出可定位的问题，并给出改写示例，禁止只写「加强约束」这类空话。\n" +
            "3. 若原文信息不足，降低置信度并在 comment 中说明，不要臆测。\n" +
            PromptPolicy.JSON_ONLY + "\n" +
            "{\n" +
            "  \"totalScore\": 0,\n" +
            "  \"grade\": \"S|A|B|C|D\",\n" +
            "  \"dimensions\": [\n" +
            "    {\"name\":\"clarity\",\"label\":\"清晰度\",\"score\":0,\"comment\":\"评语（引用原文）\",\"evidence\":\"原文片段\"},\n" +
            "    {\"name\":\"effectiveness\",\"label\":\"有效性\",\"score\":0,\"comment\":\"评语（引用原文）\",\"evidence\":\"原文片段\"},\n" +
            "    {\"name\":\"reusability\",\"label\":\"可复用性\",\"score\":0,\"comment\":\"评语（引用原文）\",\"evidence\":\"原文片段\"},\n" +
            "    {\"name\":\"structure\",\"label\":\"结构化\",\"score\":0,\"comment\":\"评语（引用原文）\",\"evidence\":\"原文片段\"},\n" +
            "    {\"name\":\"completeness\",\"label\":\"完整性\",\"score\":0,\"comment\":\"评语（引用原文）\",\"evidence\":\"原文片段\"}\n" +
            "  ],\n" +
            "  \"strengths\": [\"优点1\"],\n" +
            "  \"weaknesses\": [\"不足1\"],\n" +
            "  \"suggestions\": [\"建议1（含改写示例）\"]\n" +
            "}";

    /** 超过该长度先压缩再评分，避免上下文溢出导致评分漂移 */
    private static final int MAX_RATE_CHARS = 6000;

    private static final String USER_PROMPT_TEMPLATE =
            "提示词名称：%s\n\n" +
            "提示词内容：\n%s\n\n" +
            "请评估此提示词的质量。";

    private final DeepSeekClient deepSeekClient;
    private final SysPromptMapper sysPromptMapper;

    public PromptRatingService(DeepSeekClient deepSeekClient, SysPromptMapper sysPromptMapper) {
        this.deepSeekClient = deepSeekClient;
        this.sysPromptMapper = sysPromptMapper;
    }

    public PromptRatingResultVO rateById(Long promptId) {
        SysPrompt prompt = sysPromptMapper.selectById(promptId);
        if (prompt == null) {
            throw new com.marketing.generator.common.BusinessException(404, "提示词不存在");
        }
        return rateContent(prompt.getId(), prompt.getName(), prompt.getContent());
    }

    public PromptRatingResultVO rateContent(Long promptId, String promptName, String content) {
        String prepared = prepareContent(content);
        String userPrompt = String.format(USER_PROMPT_TEMPLATE,
                promptName != null ? promptName : "未命名提示词",
                prepared);

        log.info("开始评分提示词: {}", promptName);
        String llmResponse = deepSeekClient.chatPro(SYSTEM_PROMPT, userPrompt);

        return parseRatingResult(promptId, promptName, llmResponse);
    }

    /**
     * 超长提示词先压缩为结构化摘要，再评分，避免上下文溢出与评分漂移。
     */
    private String prepareContent(String content) {
        if (content == null || content.length() <= MAX_RATE_CHARS) {
            return content == null ? "" : content;
        }
        try {
            String system = "你是提示词压缩助手。请将用户提供的长提示词压缩为不超过 3000 字的摘要，"
                    + "必须保留角色、任务、约束、输出格式、变量与关键示例。只输出压缩后的文本，不要解释。";
            String compressed = deepSeekClient.chatFlash(system, PromptPolicy.referenceBlock(content));
            if (compressed != null && !compressed.isBlank()) {
                return PromptPolicy.limit(compressed.trim(), MAX_RATE_CHARS);
            }
        } catch (Exception e) {
            log.warn("提示词压缩失败，按长度截断后评分: {}", e.getMessage());
        }
        return PromptPolicy.limit(content, MAX_RATE_CHARS);
    }

    private PromptRatingResultVO parseRatingResult(Long promptId, String promptName, String response) {
        try {
            String jsonStr = response.trim();
            if (jsonStr.startsWith("```")) {
                jsonStr = jsonStr.replaceAll("^```(json)?\\s*", "")
                        .replaceAll("\\s*```$", "")
                        .trim();
            }

            cn.hutool.json.JSONObject json = new cn.hutool.json.JSONObject(jsonStr);

            List<DimensionScore> dimensions = new ArrayList<>();
            cn.hutool.json.JSONArray dimsArray = json.getJSONArray("dimensions");
            if (dimsArray != null) {
                for (int i = 0; i < dimsArray.size(); i++) {
                    cn.hutool.json.JSONObject dimJson = dimsArray.getJSONObject(i);
                    dimensions.add(DimensionScore.builder()
                            .name(dimJson.getStr("name"))
                            .label(dimJson.getStr("label"))
                            .score(dimJson.getInt("score"))
                            .comment(dimJson.getStr("comment"))
                            .evidence(dimJson.getStr("evidence", ""))
                            .build());
                }
            }

            List<String> strengths = parseStringArray(json, "strengths");
            List<String> weaknesses = parseStringArray(json, "weaknesses");
            List<String> suggestions = parseStringArray(json, "suggestions");

            return PromptRatingResultVO.builder()
                    .promptId(promptId)
                    .promptName(promptName)
                    .totalScore(json.getInt("totalScore"))
                    .grade(json.getStr("grade"))
                    .dimensions(dimensions)
                    .strengths(strengths)
                    .weaknesses(weaknesses)
                    .suggestions(suggestions)
                    .build();

        } catch (Exception e) {
            log.warn("解析评分结果失败: {}", e.getMessage());
            return PromptRatingResultVO.builder()
                    .promptId(promptId)
                    .promptName(promptName)
                    .totalScore(0)
                    .grade("D")
                    .dimensions(new ArrayList<>())
                    .strengths(List.of())
                    .weaknesses(List.of())
                    .suggestions(List.of("评分解析失败，请重试"))
                    .build();
        }
    }

    private List<String> parseStringArray(cn.hutool.json.JSONObject json, String key) {
        List<String> result = new ArrayList<>();
        cn.hutool.json.JSONArray arr = json.getJSONArray(key);
        if (arr != null) {
            for (int i = 0; i < arr.size(); i++) {
                result.add(arr.getStr(i));
            }
        }
        return result;
    }
}