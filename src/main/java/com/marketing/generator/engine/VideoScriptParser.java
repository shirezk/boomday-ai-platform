package com.marketing.generator.engine;

import cn.hutool.json.JSONArray;
import cn.hutool.json.JSONObject;
import cn.hutool.json.JSONUtil;
import com.marketing.generator.dto.DouyinScript;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class VideoScriptParser {

    private VideoScriptParser() {
    }

    private static final Pattern THINK_PATTERN = Pattern.compile("<think>[\\s\\S]*?</think>", Pattern.CASE_INSENSITIVE);
    private static final Pattern CODE_BLOCK_PATTERN = Pattern.compile("```(?:json)?\\s*([\\s\\S]*?)```", Pattern.CASE_INSENSITIVE);

    public static DouyinScript parse(String rawJson) {
        if (rawJson == null || rawJson.isBlank()) {
            throw new RuntimeException("脚本内容为空");
        }
        String cleaned = THINK_PATTERN.matcher(rawJson).replaceAll("");
        String json = extractJson(cleaned);
        JSONObject obj;
        try {
            obj = JSONUtil.parseObj(json);
        } catch (Exception e) {
            throw new RuntimeException("脚本JSON解析失败: " + e.getMessage(), e);
        }
        DouyinScript script = new DouyinScript();
        script.setTitle(firstNonEmpty(obj.getStr("title")));
        String scriptContent = firstNonEmpty(obj.getStr("script_content"), obj.getStr("scriptContent"));
        if (scriptContent == null) {
            // 兼容模型按 scenes 数组返回的情况，转换为分镜表格，避免脚本正文丢失
            scriptContent = scenesToMarkdown(obj);
        }
        script.setScriptContent(scriptContent);
        script.setVideoPrompt(firstNonEmpty(obj.getStr("video_prompt_en"), obj.getStr("video_prompt"), obj.getStr("videoPrompt")));
        script.setTags(parseTags(obj));
        return script;
    }

    /**
     * 把 scenes 数组转换为 Markdown 分镜表，兼容视频脚本类模型输出。
     */
    private static String scenesToMarkdown(JSONObject obj) {
        JSONArray scenes = obj.getJSONArray("scenes");
        if (scenes == null || scenes.isEmpty()) {
            return null;
        }
        StringBuilder sb = new StringBuilder();
        String duration = obj.getStr("duration");
        if (duration != null && !duration.isBlank()) {
            sb.append("总时长：").append(duration).append(" 秒\n\n");
        }
        String bgm = obj.getStr("bgm");
        if (bgm != null && !bgm.isBlank()) {
            sb.append("BGM：").append(oneLine(bgm)).append("\n\n");
        }
        sb.append("| 分镜 | 时间 | 画面描述 | 口播文案 | 字幕 |\n");
        sb.append("| --- | --- | --- | --- | --- |\n");
        int start = 0;
        for (int i = 0; i < scenes.size(); i++) {
            JSONObject scene = scenes.getJSONObject(i);
            if (scene == null) {
                continue;
            }
            int index = scene.getInt("index", i + 1);
            int shotDuration = scene.getInt("duration", 0);
            String time = shotDuration > 0
                    ? start + "-" + (start + shotDuration) + "s"
                    : "第 " + (i + 1) + " 镜";
            if (shotDuration > 0) {
                start += shotDuration;
            }
            sb.append("| ").append(index)
                    .append(" | ").append(time)
                    .append(" | ").append(cell(scene.getStr("visual")))
                    .append(" | ").append(cell(scene.getStr("narration")))
                    .append(" | ").append(cell(scene.getStr("subtitle")))
                    .append(" |\n");
        }
        return sb.toString();
    }

    private static String cell(String value) {
        if (value == null || value.isBlank()) {
            return "-";
        }
        return oneLine(value).replace("|", "｜");
    }

    private static String oneLine(String value) {
        return value.replaceAll("\\s+", " ").trim();
    }

    public static String toMarkdown(DouyinScript script) {
        if (script == null) {
            return "";
        }
        StringBuilder sb = new StringBuilder();
        if (script.getTitle() != null && !script.getTitle().isEmpty()) {
            sb.append("# ").append(script.getTitle()).append("\n\n");
        }
        if (script.getScriptContent() != null) {
            sb.append(script.getScriptContent());
        }
        if (script.getTags() != null && !script.getTags().isEmpty()) {
            sb.append("\n\n标签：").append(String.join("、", script.getTags()));
        }
        return sb.toString();
    }

    private static String extractJson(String cleaned) {
        String trimmed = cleaned.trim();
        Matcher codeMatcher = CODE_BLOCK_PATTERN.matcher(trimmed);
        if (codeMatcher.find()) {
            return codeMatcher.group(1).trim();
        }
        int start = trimmed.indexOf('{');
        int end = trimmed.lastIndexOf('}');
        if (start < 0 || end < 0 || end <= start) {
            throw new RuntimeException("未找到有效JSON: " + trimmed);
        }
        return trimmed.substring(start, end + 1);
    }

    private static List<String> parseTags(JSONObject obj) {
        List<String> result = new ArrayList<>();
        Object tags = obj.get("tags");
        if (tags == null) {
            return result;
        }
        if (tags instanceof JSONArray) {
            for (Object o : (JSONArray) tags) {
                if (o != null) {
                    String s = o.toString().trim();
                    if (!s.isEmpty()) {
                        result.add(s);
                    }
                }
            }
            return result;
        }
        String s = tags.toString().trim();
        if (s.isEmpty()) {
            return result;
        }
        if (s.startsWith("[")) {
            JSONArray parsed = JSONUtil.parseArray(s);
            for (Object o : parsed) {
                if (o != null) {
                    String t = o.toString().trim();
                    if (!t.isEmpty()) {
                        result.add(t);
                    }
                }
            }
            return result;
        }
        for (String part : s.split(",")) {
            String t = part.trim();
            if (!t.isEmpty()) {
                result.add(t);
            }
        }
        return result;
    }

    private static String firstNonEmpty(String... values) {
        if (values == null) {
            return null;
        }
        for (String v : values) {
            if (v != null && !v.isBlank()) {
                return v;
            }
        }
        return null;
    }
}
