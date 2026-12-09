package com.marketing.generator.service;

import cn.hutool.json.JSONArray;
import cn.hutool.json.JSONObject;
import cn.hutool.json.JSONUtil;
import com.marketing.generator.common.BusinessException;
import com.marketing.generator.dto.ViralVideoRequest;
import com.marketing.generator.dto.ViralVideoResultVO;
import com.marketing.generator.engine.PromptPolicy;
import com.marketing.generator.integration.DeepSeekClient;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * 爆款视频拆解与创作服务
 * 基于 viral-video-copywriting skill 的五步法（跳过抖音链接自动提取，采用方式B：手动提供文案）
 * 核心原则：学习方法论，拒绝内容复制
 * 1.获取视频信息 → 2.深度拆解 → 3.了解需求 → 4.创作新文案 → 5.迭代优化
 */
@Slf4j
@Service
public class ViralVideoService {

    private final DeepSeekClient deepSeekClient;

    public ViralVideoService(DeepSeekClient deepSeekClient) {
        this.deepSeekClient = deepSeekClient;
    }

    public ViralVideoResultVO analyzeAndCreate(ViralVideoRequest req) {
        validate(req);

        String system = buildSystemPrompt();
        String user = buildUserPrompt(req);

        String raw;
        try {
            raw = deepSeekClient.chatPro(system, user);
        } catch (Exception e) {
            log.error("爆款视频拆解失败, 调用LLM异常", e);
            throw new BusinessException(500, "拆解失败：" + e.getMessage());
        }

        return parseResult(raw);
    }

    private void validate(ViralVideoRequest req) {
        if (req.getReferenceText() == null || req.getReferenceText().isBlank()) {
            throw new BusinessException(400, "对标视频文案不能为空");
        }
        if (req.getUserTopic() == null || req.getUserTopic().isBlank()) {
            throw new BusinessException(400, "用户创作主题不能为空");
        }
    }

    private String buildSystemPrompt() {
        return "你是一位专业的短视频爆款文案拆解与创作专家，擅长从爆款视频中提取可复用的方法论。\n\n" +
                "## 核心原则\n" +
                "**学习方法论，拒绝内容复制**\n" +
                "- 借鉴框架，而非照搬内容\n" +
                "- 模仿技法，而非照搬语句\n" +
                "- 100%原创内容\n" +
                "- 严格对标字数和时长(误差±5%)\n\n" +
                "## 拆解维度\n" +
                "1. **开头钩子**：钩子类型(悬念/痛点/共鸣/反转/利益)、前3秒方式、吸引强度(1-10)\n" +
                "2. **文案结构**：整体结构(问题-解决方案/对比/故事/清单/递进)、各部分功能、时长占比\n" +
                "3. **表达风格**：语言风格、情感基调、句式特征、词汇特点、修辞手法\n" +
                "4. **时长节奏**：开头/中间/结尾占比、整体节奏、转换频率\n" +
                "5. **爆款要素**：前3-5个关键因素，按重要性排序\n\n" +
                "## 输出要求\n" +
                "- 文案提供 2-3 版，每版正文不超过 800 字\n" +
                "- 每版标注开头钩子、金句、转折点\n" +
                "- 每版生成英文视频提示词(Subject+Movement+Scene+Shot+Light+Atmosphere)，不超过 512 字符\n" +
                "- 总字数误差 ±5%\n" +
                PromptPolicy.COMPLIANCE + "\n" +
                PromptPolicy.OUTPUT_LANGUAGE + "\n" +
                PromptPolicy.JSON_ONLY + "\n" +
                "## 输出字段(严格 JSON)\n" +
                "{\n" +
                "  \"analysis\": {\n" +
                "    \"hook_analysis\": \"开头钩子分析\",\n" +
                "    \"structure_analysis\": \"文案结构分析\",\n" +
                "    \"style_analysis\": \"表达风格分析\",\n" +
                "    \"rhythm_analysis\": \"时长节奏分析\",\n" +
                "    \"viral_factors\": [\"爆款要素1\", \"爆款要素2\", \"爆款要素3\"],\n" +
                "    \"reusable_patterns\": \"可复用的规律\"\n" +
                "  },\n" +
                "  \"scripts\": [\n" +
                "    {\n" +
                "      \"version\": \"A\",\n" +
                "      \"style\": \"风格描述\",\n" +
                "      \"content\": \"完整文案内容\",\n" +
                "      \"word_count\": 200,\n" +
                "      \"estimated_duration\": 30,\n" +
                "      \"highlight_hook\": \"开头钩子金句\",\n" +
                "      \"highlight_quote\": \"金句\",\n" +
                "      \"video_prompt\": \"Subject: ... Movement: ... Scene: ... Shot: ... Light: ... Atmosphere: ...\"\n" +
                "    }\n" +
                "  ]\n" +
                "}";
    }

    private String buildUserPrompt(ViralVideoRequest req) {
        StringBuilder sb = new StringBuilder();
        sb.append("请拆解对标视频并创作新文案：\n\n");
        sb.append("## 对标视频信息\n");
        if (req.getReferenceTitle() != null && !req.getReferenceTitle().isBlank()) {
            sb.append("标题：").append(req.getReferenceTitle()).append("\n");
        }
        sb.append("文案：").append(req.getReferenceText()).append("\n\n");
        sb.append("## 用户创作需求\n");
        sb.append("核心内容：").append(req.getUserTopic()).append("\n");
        sb.append("目标受众：").append(req.getTargetAudience() != null ? req.getTargetAudience() : "通用受众").append("\n");
        if (req.getDeliverValue() != null && !req.getDeliverValue().isBlank()) {
            sb.append("传递价值：").append(req.getDeliverValue()).append("\n");
        }
        if (req.getStylePreference() != null && !req.getStylePreference().isBlank()) {
            sb.append("风格偏好：").append(req.getStylePreference()).append("\n");
        }
        sb.append("\n请严格按输出格式输出JSON，提供2-3版文案备选。");
        return sb.toString();
    }

    private ViralVideoResultVO parseResult(String raw) {
        ViralVideoResultVO vo = new ViralVideoResultVO();
        try {
            String cleaned = extractJson(raw);
            JSONObject obj = JSONUtil.parseObj(cleaned);

            // 解析拆解报告
            JSONObject analysisObj = obj.getJSONObject("analysis");
            ViralVideoResultVO.AnalysisReport report = new ViralVideoResultVO.AnalysisReport();
            if (analysisObj != null) {
                report.setHookAnalysis(analysisObj.getStr("hook_analysis", ""));
                report.setStructureAnalysis(analysisObj.getStr("structure_analysis", ""));
                report.setStyleAnalysis(analysisObj.getStr("style_analysis", ""));
                report.setRhythmAnalysis(analysisObj.getStr("rhythm_analysis", ""));
                report.setReusablePatterns(analysisObj.getStr("reusable_patterns", ""));

                List<String> factors = new ArrayList<>();
                JSONArray factorArr = analysisObj.getJSONArray("viral_factors");
                if (factorArr != null) {
                    for (Object o : factorArr) {
                        if (o != null) factors.add(o.toString());
                    }
                }
                if (factors.isEmpty()) factors = Arrays.asList("开头钩子吸引", "结构清晰", "情感共鸣");
                report.setViralFactors(factors);
            }
            vo.setAnalysis(report);

            // 解析文案版本
            List<ViralVideoResultVO.ScriptVersion> versions = new ArrayList<>();
            JSONArray scriptsArr = obj.getJSONArray("scripts");
            if (scriptsArr != null) {
                for (Object o : scriptsArr) {
                    if (o instanceof JSONObject) {
                        JSONObject s = (JSONObject) o;
                        ViralVideoResultVO.ScriptVersion v = new ViralVideoResultVO.ScriptVersion();
                        v.setVersion(s.getStr("version", "A"));
                        v.setStyle(s.getStr("style", ""));
                        v.setContent(s.getStr("content", ""));
                        v.setWordCount(s.getInt("word_count", 0));
                        v.setEstimatedDuration(s.getInt("estimated_duration", 30));
                        v.setHighlightHook(s.getStr("highlight_hook", ""));
                        v.setHighlightQuote(s.getStr("highlight_quote", ""));
                        v.setVideoPrompt(s.getStr("video_prompt", ""));
                        versions.add(v);
                    }
                }
            }
            if (versions.isEmpty()) {
                ViralVideoResultVO.ScriptVersion fallback = new ViralVideoResultVO.ScriptVersion();
                fallback.setVersion("A");
                fallback.setStyle("默认");
                fallback.setContent(raw);
                fallback.setWordCount(0);
                fallback.setEstimatedDuration(30);
                versions.add(fallback);
            }
            vo.setScripts(versions);
        } catch (Exception e) {
            log.warn("解析爆款拆解JSON失败，使用原始文本。raw={}", raw, e);
            ViralVideoResultVO.AnalysisReport report = new ViralVideoResultVO.AnalysisReport();
            report.setHookAnalysis("解析失败");
            report.setViralFactors(Arrays.asList("解析失败"));
            vo.setAnalysis(report);

            ViralVideoResultVO.ScriptVersion fallback = new ViralVideoResultVO.ScriptVersion();
            fallback.setVersion("A");
            fallback.setStyle("原始返回");
            fallback.setContent(raw);
            fallback.setEstimatedDuration(30);
            vo.setScripts(List.of(fallback));
        }
        return vo;
    }

    private String extractJson(String raw) {
        if (raw == null) return "{}";
        String trimmed = raw.trim();
        if (trimmed.startsWith("```")) {
            int start = trimmed.indexOf('\n');
            if (start != -1) trimmed = trimmed.substring(start + 1);
            int end = trimmed.lastIndexOf("```");
            if (end != -1) trimmed = trimmed.substring(0, end);
            trimmed = trimmed.trim();
        }
        int first = trimmed.indexOf('{');
        int last = trimmed.lastIndexOf('}');
        if (first != -1 && last != -1 && last > first) {
            return trimmed.substring(first, last + 1);
        }
        return trimmed;
    }
}
