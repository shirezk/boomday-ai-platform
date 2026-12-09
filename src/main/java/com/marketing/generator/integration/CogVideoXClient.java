package com.marketing.generator.integration;

import cn.hutool.json.JSONObject;
import cn.hutool.json.JSONUtil;
import com.marketing.generator.common.BusinessException;
import com.marketing.generator.config.HttpClientConfig;
import com.marketing.generator.service.ApiKeyService;
import org.springframework.stereotype.Component;

import java.util.List;

@Component
public class CogVideoXClient extends AbstractApiClient {

    private static final String SUBMIT_URL = "https://open.bigmodel.cn/api/paas/v4/videos/generations";
    private static final String QUERY_URL = "https://open.bigmodel.cn/api/paas/v4/async-result/";
    private static final String PROVIDER = "zhipu_video";

    private static final int MAX_PROMPT_LENGTH = 512;
    private static final String DEFAULT_QUALITY = "speed";

    public CogVideoXClient(ApiKeyService apiKeyService, HttpClientConfig httpClientConfig) {
        super(apiKeyService, httpClientConfig);
    }

    public String submitVideo(String model, String prompt) {
        return doSubmit(model, prompt, null, null, null, null, null, null);
    }

    public String submitVideo(String model, String prompt, String duration, String aspectRatio) {
        return doSubmit(model, prompt, null, parseDuration(duration), mapSize(aspectRatio), null, null, null);
    }

    public String submitVideo(String model, String prompt, String referenceImage) {
        return doSubmit(model, prompt, referenceImage, null, null, null, null, null);
    }

    public String submitVideo(String model, String prompt, String referenceImage,
                              String duration, String aspectRatio) {
        return doSubmit(model, prompt, referenceImage, parseDuration(duration), mapSize(aspectRatio), null, null, null);
    }

    public String submitVideo(String model, String prompt, String referenceImage,
                              String duration, String aspectRatio, String quality) {
        return doSubmit(model, prompt, referenceImage, parseDuration(duration), mapSize(aspectRatio), quality, null, null);
    }

    /**
     * 全参数视频提交，支持画质/帧率/分辨率/音效
     */
    public String submitVideo(String model, String prompt, String referenceImage,
                              String duration, String size, String quality,
                              Integer fps, Boolean withAudio) {
        return doSubmit(model, prompt, referenceImage, parseDuration(duration), size, quality, fps, withAudio);
    }

    private String doSubmit(String model, String prompt, String referenceImage,
                            Integer duration, String size, String quality,
                            Integer fps, Boolean withAudio) {
        JSONObject body = new JSONObject();
        body.set("model", model);
        body.set("prompt", truncatePrompt(prompt));
        // 关闭AI水印；智谱要求账号先在「个人中心-安全管理-去水印管理」签署免责声明
        body.set("watermark_enabled", false);
        if (referenceImage != null && !referenceImage.isBlank()) {
            body.set("image_url", referenceImage);
        }
        if (duration != null && duration > 0) {
            body.set("duration", duration);
        }
        if (size != null && !size.isBlank()) {
            body.set("size", size);
        }
        body.set("quality", normalizeQuality(quality));
        if (fps != null && (fps == 30 || fps == 60)) {
            body.set("fps", fps);
        }
        if (withAudio != null) {
            body.set("with_audio", withAudio);
        }
        // 多 Key 场景下依次尝试，避免第一个 Key 失效或余额不足导致视频生成整体不可用
        List<String> keys = enabledKeys(PROVIDER);
        if (keys == null || keys.isEmpty()) {
            throw new BusinessException(500,
                    "未配置智谱 API Key：请在管理后台「API密钥」新增 provider=zhipu_video 的启用 Key");
        }
        BusinessException lastError = null;
        for (int i = 0; i < keys.size(); i++) {
            String key = keys.get(i) == null ? null : keys.get(i).trim();
            try {
                String resp = doPost(SUBMIT_URL, jsonHeaders(key), body.toString(),
                        httpClientConfig.getConnectTimeout(), httpClientConfig.getReadTimeout());
                rememberTaskKey(extractId(resp), key);
                return resp;
            } catch (BusinessException e) {
                if (!isKeyLevelError(e.getMessage())) {
                    throw e;
                }
                lastError = e;
                logKeyRetry("智谱视频提交", i, keys.size(), key);
            }
        }
        throw new BusinessException(500, "智谱视频提交调用失败：已尝试 " + keys.size()
                + " 个 zhipu_video Key 均不可用（鉴权失败/余额不足/限流）"
                + (lastError != null ? "，最后错误: " + lastError.getMessage() : "")
                + "，请到管理后台「API密钥」检查 Key 是否正确、启用且余额充足");
    }

    private String extractId(String resp) {
        try {
            return JSONUtil.parseObj(resp).getStr("id");
        } catch (Exception e) {
            return null;
        }
    }

    private String truncatePrompt(String prompt) {
        if (prompt == null) {
            return null;
        }
        String trimmed = prompt.trim();
        return trimmed.length() > MAX_PROMPT_LENGTH ? trimmed.substring(0, MAX_PROMPT_LENGTH) : trimmed;
    }

    private String normalizeQuality(String quality) {
        if ("speed".equalsIgnoreCase(quality) || "quality".equalsIgnoreCase(quality)) {
            return quality.toLowerCase();
        }
        return DEFAULT_QUALITY;
    }

    public String queryVideo(String id) {
        String url = QUERY_URL + id;
        // 优先使用提交任务时的 Key，保证同一账号查询
        String cached = cachedTaskKey(id);
        if (cached != null) {
            try {
                return doGet(url, bearerHeaders(cached),
                        httpClientConfig.getConnectTimeout(), httpClientConfig.getReadTimeout());
            } catch (BusinessException e) {
                if (!isKeyLevelError(e.getMessage())) {
                    throw e;
                }
                forgetTaskKey(id);
                logKeyRetry("智谱视频查询(缓存Key)", 0, 1, cached);
            }
        }
        List<String> keys = enabledKeys(PROVIDER);
        BusinessException lastError = null;
        for (int i = 0; i < keys.size(); i++) {
            String key = keys.get(i) == null ? null : keys.get(i).trim();
            try {
                String resp = doGet(url, bearerHeaders(key),
                        httpClientConfig.getConnectTimeout(), httpClientConfig.getReadTimeout());
                rememberTaskKey(id, key);
                return resp;
            } catch (BusinessException e) {
                lastError = e;
                logKeyRetry("智谱视频查询", i, keys.size(), key);
            }
        }
        throw lastError != null ? lastError
                : new BusinessException(500, "智谱视频查询失败：未配置可用的 zhipu_video Key");
    }

    private Integer parseDuration(String duration) {
        if (duration == null || duration.isBlank()) {
            return null;
        }
        try {
            int d = Integer.parseInt(duration.trim());
            if (d == 5 || d == 10) {
                return d;
            }
            return d <= 5 ? 5 : 10;
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private String mapSize(String aspectRatio) {
        if (aspectRatio == null || aspectRatio.isBlank()) {
            return null;
        }
        String ar = aspectRatio.trim();
        if ("16:9".equals(ar) || "16/9".equals(ar)) {
            return "1920x1080";
        }
        if ("9:16".equals(ar) || "9/16".equals(ar)) {
            return "1080x1920";
        }
        if ("1:1".equals(ar) || "1/1".equals(ar)) {
            return "1024x1024";
        }
        return null;
    }
}
