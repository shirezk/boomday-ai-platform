package com.marketing.generator.service;

import cn.hutool.json.JSONArray;
import cn.hutool.json.JSONObject;
import cn.hutool.json.JSONUtil;
import com.marketing.generator.common.BusinessException;
import com.marketing.generator.dto.EcommerceVideoRequest;
import com.marketing.generator.dto.EcommerceVideoResultVO;
import com.marketing.generator.engine.PromptPolicy;
import com.marketing.generator.integration.DeepSeekClient;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * 电商视频营销脚本生成服务
 * 基于 ecommerce-video-marketing skill 的6阶段创作流程与黄金叙事结构
 * 痛点切入(3-5s) → 产品展示(5-8s) → 痛点解决(3-5s)
 */
@Slf4j
@Service
public class EcommerceVideoService {

    private final DeepSeekClient deepSeekClient;

    public EcommerceVideoService(DeepSeekClient deepSeekClient) {
        this.deepSeekClient = deepSeekClient;
    }

    public EcommerceVideoResultVO generateScript(EcommerceVideoRequest req) {
        validate(req);

        String system = buildSystemPrompt();
        String user = buildUserPrompt(req);

        String raw;
        try {
            raw = deepSeekClient.chatPro(system, user);
        } catch (Exception e) {
            log.error("电商视频脚本生成失败, 调用LLM异常", e);
            throw new BusinessException(500, "脚本生成失败：" + e.getMessage());
        }

        return parseResult(raw, req);
    }

    private void validate(EcommerceVideoRequest req) {
        if (req.getProductName() == null || req.getProductName().isBlank()) {
            throw new BusinessException(400, "商品名称不能为空");
        }
        if (req.getSellingPoints() == null || req.getSellingPoints().isBlank()) {
            throw new BusinessException(400, "核心卖点不能为空");
        }
        if (req.getTargetAudience() == null || req.getTargetAudience().isBlank()) {
            throw new BusinessException(400, "目标人群不能为空");
        }
    }

    private String buildSystemPrompt() {
        return "你是一位专业的电商视频营销创作专家，精通6阶段创作流程和黄金叙事结构。\n\n" +
                "## 核心方法论\n" +
                "### 6阶段创作流程\n" +
                "1. 任务启动 2. 需求定义 3. 商品理解 4. 脚本创作 5. 镜头设计 6. 后期优化\n\n" +
                "### 黄金叙事结构\n" +
                "- 痛点切入(3-5秒)：快速引发目标人群共鸣，用具体场景代入\n" +
                "- 产品展示(5-8秒)：展示产品如何解决痛点，功能演示+优势对比\n" +
                "- 痛点解决(3-5秒)：强化购买动机，结果呈现+情感升华+行动号召\n\n" +
                "### 镜头语言\n" +
                "- 特写：展示产品细节(LOGO/材质/功能按钮)\n" +
                "- 中景：展示使用场景(用户与产品互动)\n" +
                "- 远景：展示整体环境\n" +
                "- 运镜：推/拉/摇/移/跟/环绕\n\n" +
                "## 输出要求\n" +
                "1. 脚本采用 Markdown 格式，包含三幕结构标注，正文不超过 800 字\n" +
                "2. 视频提示词为英文，遵循 Subject+Movement+Scene+Shot+Light+Atmosphere 公式，不超过 512 字符\n" +
                "3. 镜头建议 3-5 条，每条不超过 40 字\n" +
                "4. shot_suggestions 数组最多 5 项\n" +
                PromptPolicy.COMPLIANCE + "\n" +
                PromptPolicy.OUTPUT_LANGUAGE + "\n" +
                PromptPolicy.JSON_ONLY + "\n" +
                "## 输出字段\n" +
                "{\n" +
                "  \"title\": \"脚本标题（20字以内）\",\n" +
                "  \"pain_point\": \"提炼的核心痛点（50字以内）\",\n" +
                "  \"script\": \"完整Markdown脚本，含【痛点切入】【产品展示】【痛点解决】三幕标注\",\n" +
                "  \"video_prompt\": \"Subject: ... Movement: ... Scene: ... Shot: ... Light: ... Atmosphere: ...\",\n" +
                "  \"shot_suggestions\": [\"镜头建议1\", \"镜头建议2\", \"镜头建议3\"],\n" +
                "  \"post_production\": \"字幕/音乐/音效建议\"\n" +
                "}";
    }

    private String buildUserPrompt(EcommerceVideoRequest req) {
        StringBuilder sb = new StringBuilder();
        sb.append("请根据以下商品信息创作营销视频脚本：\n\n");
        sb.append("商品名称：").append(req.getProductName()).append("\n");
        sb.append("商品品类：").append(req.getCategory() != null ? req.getCategory() : "other").append("\n");
        if (req.getPrice() != null && !req.getPrice().isBlank()) {
            sb.append("商品价格：").append(req.getPrice()).append("\n");
        }
        sb.append("核心卖点：").append(req.getSellingPoints()).append("\n");
        sb.append("目标人群：").append(req.getTargetAudience()).append("\n");
        sb.append("视频风格：").append(req.getVideoStyle() != null ? req.getVideoStyle() : "lifestyle").append("\n");
        sb.append("视频时长：").append(req.getDuration() != null ? req.getDuration() : 30).append("秒\n");
        sb.append("目标平台：").append(req.getPlatform() != null ? req.getPlatform() : "抖音").append("\n");
        if (req.getPainPoint() != null && !req.getPainPoint().isBlank()) {
            sb.append("核心痛点：").append(req.getPainPoint()).append("\n");
        } else {
            sb.append("核心痛点：请AI根据目标人群自动提炼\n");
        }
        sb.append("\n请按黄金叙事结构创作，直接输出JSON。");
        return sb.toString();
    }

    private EcommerceVideoResultVO parseResult(String raw, EcommerceVideoRequest req) {
        EcommerceVideoResultVO vo = new EcommerceVideoResultVO();
        vo.setProductName(req.getProductName());
        vo.setTargetAudience(req.getTargetAudience());
        vo.setVideoStyle(req.getVideoStyle());
        vo.setDuration(req.getDuration() != null ? req.getDuration() : 30);

        try {
            String cleaned = extractJson(raw);
            JSONObject obj = JSONUtil.parseObj(cleaned);
            vo.setTitle(obj.getStr("title", req.getProductName() + "营销视频"));
            vo.setPainPoint(obj.getStr("pain_point", req.getPainPoint()));
            vo.setScript(obj.getStr("script", ""));
            vo.setVideoPrompt(obj.getStr("video_prompt", ""));
            vo.setPostProduction(obj.getStr("post_production", ""));

            List<String> shots = new ArrayList<>();
            JSONArray shotArr = obj.getJSONArray("shot_suggestions");
            if (shotArr != null) {
                for (Object o : shotArr) {
                    if (o != null) shots.add(o.toString());
                }
            }
            if (shots.isEmpty()) {
                shots = Arrays.asList("中景：展示使用场景", "特写：展示产品核心功能", "全景：展示使用后的美好结果");
            }
            vo.setShotSuggestions(shots);
        } catch (Exception e) {
            log.warn("解析电商脚本JSON失败，使用原始文本。raw={}", raw, e);
            vo.setTitle(req.getProductName() + "营销视频");
            vo.setPainPoint(req.getPainPoint());
            vo.setScript(raw);
            vo.setVideoPrompt("");
            vo.setShotSuggestions(Arrays.asList("中景：展示使用场景", "特写：展示产品核心功能"));
            vo.setPostProduction("");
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
