package com.marketing.generator.engine;

import cn.hutool.json.JSONArray;
import cn.hutool.json.JSONObject;
import cn.hutool.json.JSONUtil;
import com.marketing.generator.service.LlmDispatchService;
import com.marketing.generator.integration.MinimaxMediaClient;
import com.marketing.generator.service.PromptTemplateService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Component
public class XiaohongshuImageFlow {

    private static final Logger log = LoggerFactory.getLogger(XiaohongshuImageFlow.class);

    public static final String DEFAULT_PROMPT =
            "xiaohongshu cover, warm soft lighting, aesthetic lifestyle, product showcase, cozy atmosphere, high detail, 4k";

    private static final Pattern CODE_BLOCK_PATTERN = Pattern.compile("(?s)```[a-zA-Z]*\\s*(.*?)\\s*```");
    private static final Pattern THINK_PATTERN = Pattern.compile("(?s)<think>.*?</think>");
    private static final Pattern THINK_OPEN_PATTERN = Pattern.compile("(?s)<think>.*");
    private static final Pattern THINK_CLOSE_PATTERN = Pattern.compile("(?s).*</think>");

    private final LlmDispatchService llmDispatchService;
    private final MinimaxMediaClient minimaxMediaClient;
    private final PromptTemplateService promptTemplateService;

    public XiaohongshuImageFlow(LlmDispatchService llmDispatchService, MinimaxMediaClient minimaxMediaClient, PromptTemplateService promptTemplateService) {
        this.llmDispatchService = llmDispatchService;
        this.minimaxMediaClient = minimaxMediaClient;
        this.promptTemplateService = promptTemplateService;
    }

    public XiaohongshuImageFlow.ImageGenResult generateImagesWithDetail(String llmModel, String content) {
        return generateImagesWithDetail(llmModel, content, null);
    }

    public XiaohongshuImageFlow.ImageGenResult generateImagesWithDetail(String llmModel, String content,
                                                                        com.marketing.generator.dto.ImageGenParams params) {
        try {
            log.info("开始生成小红书封面图片, content长度={}", content.length());
            String imageSkill = promptTemplateService.getImageSkill();
            String rawPrompt = llmDispatchService.chat(llmModel, imageSkill, content);
            log.info("Mimo生成封面提示词完成, rawPrompt长度={}", rawPrompt == null ? 0 : rawPrompt.length());
            String cleaned = cleanPrompt(rawPrompt);
            log.info("清洗后提示词: {}", cleaned);
            String json = minimaxMediaClient.generateImage(cleaned, params);
            log.info("MiniMax图片生成响应: {}", json);
            List<String> urls = extractImageUrls(json);
            log.info("提取到图片URL数量: {}", urls == null ? 0 : urls.size());
            if (urls == null || urls.isEmpty()) {
                String snippet = json == null ? "null" : (json.length() > 300 ? json.substring(0, 300) : json);
                return new XiaohongshuImageFlow.ImageGenResult(new ArrayList<>(),
                        "MiniMax图片API未返回有效URL, 响应: " + snippet);
            }
            return new XiaohongshuImageFlow.ImageGenResult(urls, null);
        } catch (Exception e) {
            log.error("小红书图片生成失败: {}", e.getMessage(), e);
            return new XiaohongshuImageFlow.ImageGenResult(new ArrayList<>(), e.getMessage());
        }
    }

    public List<String> generateImages(String llmModel, String content) {
        return generateImagesWithDetail(llmModel, content).getUrls();
    }

    public static class ImageGenResult {
        private final List<String> urls;
        private final String errorMsg;

        public ImageGenResult(List<String> urls, String errorMsg) {
            this.urls = urls;
            this.errorMsg = errorMsg;
        }

        public List<String> getUrls() {
            return urls;
        }

        public String getErrorMsg() {
            return errorMsg;
        }
    }

    public String cleanPrompt(String rawPrompt) {
        if (rawPrompt == null || rawPrompt.isBlank()) {
            return DEFAULT_PROMPT;
        }
        String s = rawPrompt;
        s = THINK_PATTERN.matcher(s).replaceAll("");
        s = THINK_OPEN_PATTERN.matcher(s).replaceAll("");
        s = THINK_CLOSE_PATTERN.matcher(s).replaceAll("");

        Matcher codeBlock = CODE_BLOCK_PATTERN.matcher(s);
        if (codeBlock.find()) {
            s = codeBlock.group(1);
        }

        StringBuilder sb = new StringBuilder();
        for (String line : s.split("\\R")) {
            String t = line.trim();
            if (t.length() < 5) {
                continue;
            }
            if (sb.length() > 0) {
                sb.append("\n");
            }
            sb.append(t);
        }
        String result = sb.toString().trim();
        return result.isEmpty() ? DEFAULT_PROMPT : result;
    }

    public static List<String> extractImageUrls(String json) {
        List<String> urls = new ArrayList<>();
        if (json == null || json.isBlank()) {
            return urls;
        }
        try {
            JSONObject root = JSONUtil.parseObj(json);
            collectUrls(root, urls);
        } catch (Exception e) {
            return urls;
        }
        return urls;
    }

    private static void collectUrls(Object node, List<String> urls) {
        if (node instanceof JSONObject obj) {
            for (String key : obj.keySet()) {
                Object child = obj.get(key);
                if (isUrlKey(key) && child instanceof String) {
                    String v = (String) child;
                    if (!v.isBlank()) {
                        urls.add(v);
                    }
                } else if (("urls".equals(key) || "image_urls".equals(key)) && child instanceof JSONArray arr) {
                    for (Object item : arr) {
                        if (item instanceof String && !((String) item).isBlank()) {
                            urls.add((String) item);
                        }
                    }
                } else if (child != null) {
                    collectUrls(child, urls);
                }
            }
        } else if (node instanceof JSONArray arr) {
            for (Object item : arr) {
                if (item != null) {
                    collectUrls(item, urls);
                }
            }
        }
    }

    private static boolean isUrlKey(String key) {
        return "url".equals(key) || "image_url".equals(key) || "b64_image".equals(key);
    }
}
