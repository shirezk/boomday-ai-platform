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
 * 火山方舟（Doubao Seedream）图片生成客户端。
 * 文档：POST https://ark.cn-beijing.volces.com/api/v3/images/generations
 * 鉴权：Authorization: Bearer $ARK_API_KEY（长效 Key，cn-beijing 区域）
 * 说明：Seedream 5.0 pro / flash 单次仅生成一张图，不支持 sequential_image_generation。
 */
@Component
public class VolcArkImageClient extends AbstractApiClient {

    private static final Logger log = LoggerFactory.getLogger(VolcArkImageClient.class);

    private static final String IMAGE_URL = "https://ark.cn-beijing.volces.com/api/v3/images/generations";

    /** 后台 API 密钥使用的 provider 标识，同时作为模型 provider 判定值。 */
    public static final String PROVIDER = "volcengine";

    public VolcArkImageClient(ApiKeyService apiKeyService, HttpClientConfig httpClientConfig) {
        super(apiKeyService, httpClientConfig);
    }

    /**
     * 生成图片，返回方舟原始响应 JSON。
     * 参考图支持公网 URL 或 data:image/xxx;base64 内联数据。
     */
    public String generateImage(String model, String prompt, String aspectRatio, String referenceImage) {
        JSONObject body = new JSONObject();
        body.set("model", model);
        body.set("prompt", prompt);
        body.set("size", mapSize(aspectRatio));
        body.set("output_format", "png");
        body.set("response_format", "url");
        // 方舟默认 watermark=true，会在右下角加“AI 生成”水印，商用出图需关闭
        body.set("watermark", false);
        if (referenceImage != null && !referenceImage.isBlank()) {
            body.set("image", referenceImage.trim());
        }
        List<String> keys = enabledKeys(PROVIDER);
        if (keys == null || keys.isEmpty()) {
            throw new BusinessException(500,
                    "未配置火山方舟 API Key：请在管理后台「API密钥」新增 provider=volcengine 的启用 Key");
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
                String resp = doPost(IMAGE_URL, jsonHeaders(key), body.toString(),
                        httpClientConfig.getConnectTimeout(), httpClientConfig.getReadTimeout());
                validateResponse(resp);
                return resp;
            } catch (BusinessException e) {
                if (!isKeyLevelError(e.getMessage())) {
                    throw e;
                }
                lastError = e;
                logKeyRetry("火山方舟图片生成", i, keys.size(), key);
            }
        }
        throw new BusinessException(500, "火山方舟图片生成调用失败：已尝试 " + keys.size()
                + " 个 volcengine Key（尾号 " + tried + "）均不可用（鉴权失败/余额不足/限流）"
                + (lastError != null ? "，最后错误: " + lastError.getMessage() : "")
                + "，请检查 Key 是否正确、启用且余额充足");
    }

    /**
     * 方舟业务错误统一转为可读异常，避免上层误判为“未返回图片”。
     */
    public void validateResponse(String resp) {
        if (resp == null || resp.isBlank()) {
            throw new BusinessException(500, "火山方舟图片生成失败: 空响应");
        }
        JSONObject obj;
        try {
            obj = JSONUtil.parseObj(resp);
        } catch (Exception e) {
            throw new BusinessException(500, "火山方舟图片生成失败: 响应无法解析");
        }
        JSONObject error = obj.getJSONObject("error");
        if (error != null) {
            String code = error.getStr("code");
            String message = error.getStr("message", error.toString());
            log.warn("火山方舟图片生成失败 code={}, message={}", code, message);
            throw new BusinessException(500, "火山方舟图片生成失败"
                    + (code == null || code.isBlank() ? "" : "[" + code + "]") + ": " + message);
        }
    }

    /**
     * 提取首张图片地址，兼容 url 与 b64_json 两种返回方式。
     */
    public String extractFirstImage(String resp) {
        validateResponse(resp);
        JSONArray data = JSONUtil.parseObj(resp).getJSONArray("data");
        if (data == null || data.isEmpty()) {
            throw new BusinessException(500, "火山方舟图片生成失败: 未返回图片数据");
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
        throw new BusinessException(500, "火山方舟图片生成失败: 响应缺少图片地址");
    }

    /**
     * 画幅 → Seedream 5.0 像素尺寸。
     * 采用 1.5K 档（总像素约 236 万），位于官方 92.16 万 ~ 462.4 万区间，
     * 且不超过 261 万像素计价档，避免 2K 触发更高单价。
     */
    public static String mapSize(String aspectRatio) {
        if (aspectRatio == null || aspectRatio.isBlank()) {
            return "1536x1536";
        }
        switch (aspectRatio.trim()) {
            case "16:9":
            case "16/9":
                return "2048x1152";
            case "9:16":
            case "9/16":
                return "1152x2048";
            case "4:3":
            case "4/3":
                return "1792x1344";
            case "3:4":
            case "3/4":
                return "1344x1792";
            case "3:2":
            case "3/2":
                return "1872x1248";
            case "2:3":
            case "2/3":
                return "1248x1872";
            case "21:9":
            case "21/9":
                return "2352x1008";
            case "1:1":
            case "1/1":
            default:
                return "1536x1536";
        }
    }
}
