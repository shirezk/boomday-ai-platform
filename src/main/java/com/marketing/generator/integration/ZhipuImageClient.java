package com.marketing.generator.integration;

import cn.hutool.json.JSONArray;
import cn.hutool.json.JSONObject;
import cn.hutool.json.JSONUtil;
import com.marketing.generator.common.BusinessException;
import com.marketing.generator.config.HttpClientConfig;
import com.marketing.generator.service.ApiKeyService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * 智谱图片生成客户端（GLM-Image / CogView-4）。
 * 说明：后台图片模型配置的 provider 与视频共用 zhipu_video 通道，Key 也复用同一组。
 * zhipu_video 为视频任务的粘性 Provider，但图片是无状态调用，
 * 这里按顺序尝试全部启用 Key，避免某个账号 Key 失效导致图片整体不可用。
 */
@Component
public class ZhipuImageClient extends AbstractApiClient {

    private static final Logger log = LoggerFactory.getLogger(ZhipuImageClient.class);

    private static final String IMAGE_URL = "https://open.bigmodel.cn/api/paas/v4/images/generations";
    private static final String PROVIDER = "zhipu_video";

    public ZhipuImageClient(ApiKeyService apiKeyService, HttpClientConfig httpClientConfig) {
        super(apiKeyService, httpClientConfig);
    }

    /**
     * 生成图片，返回智谱原始响应JSON。Key 鉴权失败/余额不足/限流时自动切换下一个启用 Key。
     */
    public String generateImage(String model, String prompt, String aspectRatio) {
        JSONObject body = new JSONObject();
        body.set("model", model);
        body.set("prompt", prompt);
        body.set("size", mapSize(aspectRatio));
        // 关闭 AIGC 角标水印，避免成图右下角出现“AI生成”标识（需账号已签署去水印声明）
        body.set("watermark_enabled", false);
        List<String> keys = enabledKeys(PROVIDER);
        if (keys == null || keys.isEmpty()) {
            throw new BusinessException(500,
                    "未配置智谱 API Key：请在管理后台「API密钥」新增 provider=zhipu_video 的启用 Key");
        }
        StringBuilder tried = new StringBuilder();
        BusinessException lastError = null;
        for (int i = 0; i < keys.size(); i++) {
            String key = keys.get(i) == null ? null : keys.get(i).trim();
            if (tried.length() > 0) {
                tried.append("、");
            }
            tried.append(tailOf(key));
            try {
                return doPost(IMAGE_URL, jsonHeaders(key), body.toString(),
                        httpClientConfig.getConnectTimeout(), httpClientConfig.getReadTimeout());
            } catch (BusinessException e) {
                if (!isKeyLevelError(e.getMessage())) {
                    throw e;
                }
                lastError = e;
                logKeyRetry("智谱图片生成", i, keys.size(), key);
            }
        }
        throw new BusinessException(500, "智谱图片API调用失败：已尝试 " + keys.size()
                + " 个 zhipu_video Key（尾号 " + tried + "）均不可用（鉴权失败/余额不足/限流）"
                + (lastError != null ? "，最后错误: " + lastError.getMessage() : "")
                + "，请到管理后台「API密钥」检查 Key 是否正确、启用且余额充足");
    }

    /**
     * 从智谱响应中提取首张图片URL；兼容 data[0].url 与 base64 结果。
     */
    public String extractFirstImage(String resp) {
        if (resp == null || resp.isBlank()) {
            return null;
        }
        JSONObject obj = JSONUtil.parseObj(resp);
        if (obj.getJSONObject("error") != null) {
            JSONObject error = obj.getJSONObject("error");
            throw new BusinessException(500, "图片生成失败: " + error.getStr("message", error.toString()));
        }
        JSONArray data = obj.getJSONArray("data");
        if (data == null || data.isEmpty()) {
            throw new BusinessException(500, "图片生成失败: 未返回图片数据");
        }
        JSONObject first = data.getJSONObject(0);
        String url = first.getStr("url");
        if (url != null && !url.isBlank()) {
            return url;
        }
        String b64 = first.getStr("b64_json");
        if (b64 != null && !b64.isBlank()) {
            return "data:image/png;base64," + b64;
        }
        log.warn("智谱图片响应无 url/b64_json: {}", resp.length() > 300 ? resp.substring(0, 300) : resp);
        return null;
    }

    /**
     * 画幅 → 智谱支持的图片尺寸。
     */
    public static String mapSize(String aspectRatio) {
        if (aspectRatio == null || aspectRatio.isBlank()) {
            return "1024x1024";
        }
        switch (aspectRatio.trim()) {
            case "16:9":
            case "16/9":
                return "1344x768";
            case "9:16":
            case "9/16":
                return "768x1344";
            case "4:3":
            case "4/3":
                return "1152x864";
            case "3:4":
            case "3/4":
                return "864x1152";
            case "1:1":
            case "1/1":
            default:
                return "1024x1024";
        }
    }
}
