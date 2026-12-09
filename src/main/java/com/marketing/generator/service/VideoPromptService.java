package com.marketing.generator.service;

import cn.hutool.json.JSONObject;
import cn.hutool.json.JSONUtil;
import com.marketing.generator.common.BusinessException;
import com.marketing.generator.dto.VideoPromptRequest;
import com.marketing.generator.dto.VideoPromptResultVO;
import com.marketing.generator.engine.PromptPolicy;
import com.marketing.generator.integration.DeepSeekClient;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

/**
 * 视频提示词优化服务
 * 基于 dream-video-prompt-generator skill 的核心公式：
 * 主体 + 运动 + 场景 + (镜头语言 + 光影 + 氛围)
 * 输出中英文双版提示词，适配 MiniMax H3 和 CogVideoX-3
 */
@Slf4j
@Service
public class VideoPromptService {

    private static final String MODULE = "video_prompt";

    private final DeepSeekClient deepSeekClient;

    public VideoPromptService(DeepSeekClient deepSeekClient) {
        this.deepSeekClient = deepSeekClient;
    }

    public VideoPromptResultVO optimizePrompt(VideoPromptRequest req) {
        if (req.getPrompt() == null || req.getPrompt().isBlank()) {
            throw new BusinessException(400, "prompt 不能为空");
        }

        String sceneType = req.getSceneType() != null && !req.getSceneType().isBlank()
                ? req.getSceneType() : "custom";
        String emotionTone = req.getEmotionTone() != null && !req.getEmotionTone().isBlank()
                ? req.getEmotionTone() : "自然流畅";
        String subject = req.getSubject() != null ? req.getSubject() : "";
        String aspectRatio = req.getAspectRatio() != null && !req.getAspectRatio().isBlank()
                ? req.getAspectRatio() : "16:9";

        String system = buildSystemPrompt();
        String user = buildUserPrompt(req.getPrompt(), sceneType, emotionTone, subject, aspectRatio);

        String raw;
        try {
            raw = deepSeekClient.chatPro(system, user);
        } catch (Exception e) {
            log.error("视频提示词优化失败, 调用LLM异常", e);
            throw new BusinessException(500, "提示词优化失败：" + e.getMessage());
        }

        return parseResult(raw, sceneType, emotionTone);
    }

    private String buildSystemPrompt() {
        return "你是一位专业的AI视频提示词生成专家，精通MiniMax H3和CogVideoX模型的提示词工程。\n\n" +
                "你的任务是根据用户输入的简单描述，生成结构化的专业视频提示词。\n\n" +
                "## 核心公式\n" +
                "提示词必须严格遵循以下公式结构：\n" +
                "**主体 + 运动 + 场景 + (镜头语言 + 光影 + 氛围)**\n\n" +
                "## 公式要素说明\n" +
                "- **主体**：人物/物体/产品的具体描述（年龄、外貌、服饰、气质等）\n" +
                "- **运动**：主体的动作描述（缓慢、流畅、连贯）\n" +
                "- **场景**：背景环境、前景元素\n" +
                "- **镜头语言**：景别（特写/中景/远景）、运动（固定/推拉/摇移）\n" +
                "- **光影**：暖调/冷调、柔光/硬光、顺光/侧光/逆光\n" +
                "- **氛围**：情绪基调、整体感觉\n\n" +
                "## 输出要求\n" +
                "1. 同时输出中文和英文两个版本\n" +
                "2. 英文版本适配MiniMax H3和CogVideoX模型\n" +
                "3. 细节具体，动作连贯，适配5-10秒短视频\n" +
                "4. 光影、氛围严格匹配情绪基调\n" +
                "5. 画面中不要出现文字、字幕、水印或 logo，并遵循用户指定的画面比例\n" +
                PromptPolicy.OUTPUT_LANGUAGE + "\n" +
                PromptPolicy.JSON_ONLY + "\n" +
                "## 输出字段\n" +
                "{\n" +
                "  \"scene_type\": \"场景类型\",\n" +
                "  \"emotion_tone\": \"情绪基调\",\n" +
                "  \"chinese_prompt\": \"主体：...。运动：...。场景：...。镜头语言：...。光影：...。氛围：...。\",\n" +
                "  \"english_prompt\": \"Subject: ... Movement: ... Scene: ... Shot: ... Light: ... Atmosphere: ... Aspect ratio: ...\",\n" +
                "  \"scene_desc\": \"分镜简要说明\",\n" +
                "  \"duration\": 5\n" +
                "}";
    }

    private String buildUserPrompt(String prompt, String sceneType, String emotionTone,
                                   String subject, String aspectRatio) {
        StringBuilder sb = new StringBuilder();
        sb.append("请根据以下信息生成专业的视频提示词：\n\n");
        sb.append("用户描述：").append(prompt).append("\n");
        sb.append("场景类型：").append(sceneType).append("\n");
        sb.append("情绪基调：").append(emotionTone).append("\n");
        sb.append("画面比例：").append(aspectRatio).append("\n");
        if (subject != null && !subject.isBlank()) {
            sb.append("主体参考：").append(subject).append("\n");
        }
        sb.append("\n请严格按照公式生成中英文双语提示词。");
        return sb.toString();
    }

    private VideoPromptResultVO parseResult(String raw, String defaultSceneType, String defaultEmotion) {
        VideoPromptResultVO vo = new VideoPromptResultVO();
        try {
            String cleaned = extractJson(raw);
            JSONObject obj = JSONUtil.parseObj(cleaned);
            vo.setSceneType(obj.getStr("scene_type", defaultSceneType));
            vo.setEmotionTone(obj.getStr("emotion_tone", defaultEmotion));
            vo.setChinesePrompt(obj.getStr("chinese_prompt", ""));
            vo.setEnglishPrompt(obj.getStr("english_prompt", ""));
            vo.setSceneDesc(obj.getStr("scene_desc", ""));
            vo.setDuration(obj.getInt("duration", 5));
        } catch (Exception e) {
            log.warn("解析LLM返回JSON失败，使用原始文本作为中文提示词。raw={}", raw, e);
            vo.setSceneType(defaultSceneType);
            vo.setEmotionTone(defaultEmotion);
            vo.setChinesePrompt(raw);
            vo.setEnglishPrompt("");
            vo.setSceneDesc("");
            vo.setDuration(5);
        }
        return vo;
    }

    private String extractJson(String raw) {
        if (raw == null) return "{}";
        String trimmed = raw.trim();
        // 移除可能的 ```json ... ``` 包裹
        if (trimmed.startsWith("```")) {
            int start = trimmed.indexOf('\n');
            if (start != -1) {
                trimmed = trimmed.substring(start + 1);
            }
            int end = trimmed.lastIndexOf("```");
            if (end != -1) {
                trimmed = trimmed.substring(0, end);
            }
            trimmed = trimmed.trim();
        }
        // 尝试提取 { ... }
        int first = trimmed.indexOf('{');
        int last = trimmed.lastIndexOf('}');
        if (first != -1 && last != -1 && last > first) {
            return trimmed.substring(first, last + 1);
        }
        return trimmed;
    }
}
