package com.marketing.generator.integration.asr;

import cn.hutool.json.JSONArray;
import cn.hutool.json.JSONObject;
import cn.hutool.json.JSONUtil;

import java.util.function.Consumer;

/**
 * MiMo 流式 ASR 响应解析器。
 * <p>
 * 官方文档未明确 chunk 是增量还是累计。这里统一做归一化：
 * <ul>
 *   <li>若新文本以已识别文本为前缀且更长，按累计模式取差量；</li>
 *   <li>否则按增量模式直接追加；</li>
 *   <li>与已识别文本完全相同的重复块直接忽略。</li>
 * </ul>
 * 两种模式都不依赖上游字段说明，避免上线后出现重复文本。
 */
final class MimoAsrStreamParser {

    private final StringBuilder fullText = new StringBuilder();
    private int seq;
    private boolean emitted;

    boolean acceptLine(String line, Consumer<AsrDelta> onDelta) {
        if (line == null) {
            return false;
        }
        String trimmed = line.trim();
        if (trimmed.isEmpty() || trimmed.startsWith(":")) {
            return false;
        }
        if (!trimmed.startsWith("data:")) {
            // 兼容少数网关返回的 NDJSON 形式
            return trimmed.startsWith("{") && acceptData(trimmed, onDelta);
        }
        String data = trimmed.substring(5).trim();
        if (data.isEmpty() || "[DONE]".equals(data)) {
            return false;
        }
        return acceptData(data, onDelta);
    }

    boolean acceptData(String data, Consumer<AsrDelta> onDelta) {
        JSONObject obj;
        try {
            obj = JSONUtil.parseObj(data);
        } catch (Exception e) {
            // 非 JSON 数据块（例如上游心跳）直接忽略
            return false;
        }
        if (obj.containsKey("error")) {
            throw new AsrException(classifyError(obj), errorMessage(obj));
        }
        JSONArray choices = obj.getJSONArray("choices");
        if (choices == null || choices.isEmpty()) {
            return false;
        }
        JSONObject choice = choices.getJSONObject(0);
        if (choice == null) {
            return false;
        }
        String raw = extractContent(choice);
        if ((raw == null || raw.isEmpty()) && obj.containsKey("text")) {
            raw = obj.getStr("text");
        }
        if (raw == null || raw.isEmpty()) {
            return false;
        }
        String delta = normalize(raw);
        if (delta.isEmpty()) {
            return false;
        }
        fullText.append(delta);
        emitted = true;
        if (onDelta != null) {
            onDelta.accept(new AsrDelta(++seq, delta, false));
        }
        return true;
    }

    /** 同步响应也复用同一套内容提取逻辑。 */
    static String extractText(JSONObject obj) {
        if (obj == null) {
            return null;
        }
        JSONArray choices = obj.getJSONArray("choices");
        if (choices != null && !choices.isEmpty()) {
            JSONObject choice = choices.getJSONObject(0);
            String text = extractContent(choice);
            if (text != null && !text.isEmpty()) {
                return text;
            }
        }
        return obj.getStr("text");
    }

    String text() {
        return fullText.toString();
    }

    boolean hasEmitted() {
        return emitted;
    }

    private String normalize(String raw) {
        String current = fullText.toString();
        if (current.isEmpty()) {
            return raw;
        }
        if (raw.equals(current)) {
            return "";
        }
        // 累计模式：新块包含已识别全部文本
        if (raw.length() > current.length() && raw.startsWith(current)) {
            return raw.substring(current.length());
        }
        // 增量模式
        return raw;
    }

    private static String extractContent(JSONObject choice) {
        if (choice == null) {
            return null;
        }
        JSONObject delta = choice.getJSONObject("delta");
        String text = contentOf(delta);
        if (text != null && !text.isEmpty()) {
            return text;
        }
        JSONObject message = choice.getJSONObject("message");
        return contentOf(message);
    }

    private static String contentOf(JSONObject node) {
        if (node == null) {
            return null;
        }
        Object content = node.get("content");
        if (content == null) {
            return null;
        }
        if (content instanceof CharSequence sequence) {
            return sequence.toString();
        }
        if (content instanceof JSONArray array) {
            StringBuilder sb = new StringBuilder();
            for (Object item : array) {
                if (item instanceof JSONObject jo) {
                    String part = jo.getStr("text");
                    if (part == null) {
                        part = jo.getStr("content");
                    }
                    if (part != null) {
                        sb.append(part);
                    }
                } else if (item != null) {
                    sb.append(item);
                }
            }
            return sb.toString();
        }
        return String.valueOf(content);
    }

    private static String errorMessage(JSONObject obj) {
        JSONObject error = obj.getJSONObject("error");
        if (error != null) {
            String message = error.getStr("message");
            if (message != null && !message.isBlank()) {
                return message;
            }
        }
        String raw = obj.getStr("error");
        return raw == null || raw.isBlank() ? "上游返回错误" : raw;
    }

    private static AsrErrorCode classifyError(JSONObject obj) {
        String message = errorMessage(obj).toLowerCase();
        if (message.contains("rate") || message.contains("limit") || message.contains("429")) {
            return AsrErrorCode.RATE_LIMITED;
        }
        if (message.contains("auth") || message.contains("key") || message.contains("401")) {
            return AsrErrorCode.UPSTREAM_AUTH;
        }
        return AsrErrorCode.UPSTREAM_ERROR;
    }
}
