package com.marketing.generator.integration;

import cn.hutool.json.JSONArray;
import cn.hutool.json.JSONObject;
import cn.hutool.json.JSONUtil;
import com.marketing.generator.common.BusinessException;
import com.marketing.generator.config.HttpClientConfig;
import com.marketing.generator.dto.ImageGenParams;
import com.marketing.generator.service.ApiKeyService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

@Component
public class MinimaxMediaClient extends AbstractApiClient {

    private static final String IMAGE_URL = "https://api.minimaxi.com/v1/image_generation";
    private static final String PROVIDER_VIDEO = "minimax_video";
    private static final String PROVIDER_IMAGE = "minimax_image";
    /** H3 视频生成 V2 接口：国内与国际站域名均可访问，按顺序容错 */
    private static final String DEFAULT_V2_BASE_URLS = "https://api.minimaxi.com,https://api.minimax.cn";
    private static final String V2_CREATE_PATH = "/v2/video_generation";
    private static final String V2_QUERY_PATH = "/v2/query/video_generation/";
    private static final int H3_MIN_DURATION = 4;
    private static final int H3_MAX_DURATION = 15;

    private final String v2BaseUrls;

    public MinimaxMediaClient(ApiKeyService apiKeyService, HttpClientConfig httpClientConfig) {
        this(apiKeyService, httpClientConfig, DEFAULT_V2_BASE_URLS);
    }

    @Autowired
    public MinimaxMediaClient(ApiKeyService apiKeyService, HttpClientConfig httpClientConfig,
                              @Value("${app.minimax.v2-base-urls:" + DEFAULT_V2_BASE_URLS + "}") String v2BaseUrls) {
        super(apiKeyService, httpClientConfig);
        this.v2BaseUrls = v2BaseUrls == null || v2BaseUrls.isBlank() ? DEFAULT_V2_BASE_URLS : v2BaseUrls;
    }

    /**
     * MiniMax-H3 系列视频生成（V2 接口）。
     * 使用 content 多模态数组；时长自动归一到 4~15 秒，分辨率按模型支持的档位归一，
     * 图生视频不传 ratio（由首帧决定）。
     */
    public String submitVideoV2(String model, String prompt, Integer duration, String aspectRatio,
                                String resolutionOrSize, String firstFrameImage) {
        if (prompt == null || prompt.isBlank()) {
            throw new BusinessException(400, "视频提示词不能为空");
        }
        boolean i2v = firstFrameImage != null && !firstFrameImage.isBlank();
        String apiModel = canonicalH3ModelName(model);
        JSONObject body = new JSONObject();
        body.set("model", apiModel);
        JSONArray content = new JSONArray();
        JSONObject text = new JSONObject();
        text.set("type", "text");
        text.set("text", prompt);
        content.add(text);
        if (i2v) {
            JSONObject image = new JSONObject();
            image.set("type", "image_url");
            JSONObject imageUrl = new JSONObject();
            imageUrl.set("url", firstFrameImage.trim());
            image.set("image_url", imageUrl);
            image.set("role", "first_frame");
            content.add(image);
        }
        body.set("content", content);
        body.set("resolution", normalizeH3Resolution(model, resolutionOrSize));
        body.set("duration", normalizeH3Duration(model, duration));
        if (!i2v) {
            body.set("ratio", normalizeH3Ratio(aspectRatio));
        }
        // 关闭 AIGC 角标水印，避免成片出现平台标识
        body.set("aigc_watermark", false);

        List<String> keys = enabledKeys(PROVIDER_VIDEO);
        List<String> bases = v2BaseUrls();
        for (String base : bases) {
            String url = base + V2_CREATE_PATH;
            for (int i = 0; i < keys.size(); i++) {
                String key = keys.get(i) == null ? null : keys.get(i).trim();
                ApiResponse resp = exchange(true, url, jsonHeaders(key), body.toString(),
                        httpClientConfig.getConnectTimeout(), httpClientConfig.getReadTimeout());
                if (resp.isOk()) {
                    rememberTaskKey(extractV2TaskId(resp.body()), key);
                    return resp.body();
                }
                if (isV2KeyFailure(resp)) {
                    logKeyRetry("MiniMax-H3视频提交", i, keys.size(), key);
                    continue;
                }
                throw new BusinessException(500, "视频任务提交失败: " + v2ErrorMessage(resp.body(), resp.status()));
            }
        }
        throw new BusinessException(500, "MiniMax-H3视频提交鉴权失败：已尝试 " + keys.size() + " 个 minimax_video Key（"
                + String.join("、", bases) + "），请到管理后台「API密钥」检查 Key 是否正确、启用或已过期");
    }

    /**
     * MiniMax-H3 系列任务查询（V2 接口），返回 {"task":{...}} 原始响应。
     */
    public String queryVideoV2(String taskId) {
        if (taskId == null || taskId.isBlank()) {
            throw new BusinessException(400, "视频任务ID不能为空");
        }
        List<String> keys = queryKeys(taskId);
        List<String> bases = v2BaseUrls();
        BusinessException lastError = null;
        for (String base : bases) {
            String url = base + V2_QUERY_PATH + taskId;
            for (int i = 0; i < keys.size(); i++) {
                String key = keys.get(i);
                ApiResponse resp = exchange(false, url, bearerHeaders(key), null,
                        httpClientConfig.getConnectTimeout(), httpClientConfig.getReadTimeout());
                if (resp.isOk()) {
                    rememberTaskKey(taskId, key);
                    return resp.body();
                }
                if (isV2KeyFailure(resp)) {
                    if (key != null && key.equals(cachedTaskKey(taskId))) {
                        forgetTaskKey(taskId);
                    }
                    logKeyRetry("MiniMax-H3视频查询", i, keys.size(), key);
                    lastError = new BusinessException(500,
                            "MiniMax-H3视频查询失败: " + v2ErrorMessage(resp.body(), resp.status()));
                    continue;
                }
                // 任务不存在可能是域名/账号不匹配，换下一个域名继续查；其他错误直接抛出
                if (resp.status() == 404 || isNotFound(resp.body())) {
                    lastError = new BusinessException(500, "视频任务不存在: " + v2ErrorMessage(resp.body(), resp.status()));
                    break;
                }
                throw new BusinessException(500, "视频任务查询失败: " + v2ErrorMessage(resp.body(), resp.status()));
            }
        }
        throw lastError != null ? lastError
                : new BusinessException(500, "MiniMax-H3视频查询鉴权失败：未配置可用的 minimax_video Key");
    }

    /**
     * MiniMax 有时以 HTTP 200 + base_resp.status_code 返回 Key 级失败：
     * 1004 鉴权失败、1008 余额不足。
     */
    private boolean isKeyLevelFailure(String resp) {
        try {
            JSONObject base = JSONUtil.parseObj(resp).getJSONObject("base_resp");
            if (base == null) {
                return false;
            }
            int code = base.getInt("status_code", 0);
            return code == 1004 || code == 1008;
        } catch (Exception e) {
            return false;
        }
    }

    /** V2 配置的基址列表，按顺序容错；去掉尾部斜杠与空项。 */
    private List<String> v2BaseUrls() {
        List<String> bases = new ArrayList<>();
        for (String raw : v2BaseUrls.split(",")) {
            String base = raw == null ? "" : raw.trim();
            while (base.endsWith("/")) {
                base = base.substring(0, base.length() - 1);
            }
            if (!base.isEmpty()) {
                bases.add(base);
            }
        }
        return bases;
    }

    /** 查询 Key 顺序：提交任务时的 Key 优先，保证同一账号查询，其余启用 Key 兜底。 */
    private List<String> queryKeys(String taskId) {
        List<String> keys = new ArrayList<>();
        String cached = cachedTaskKey(taskId);
        if (cached != null) {
            keys.add(cached);
        }
        for (String key : enabledKeys(PROVIDER_VIDEO)) {
            String trimmed = key == null ? null : key.trim();
            if (trimmed != null && !keys.contains(trimmed)) {
                keys.add(trimmed);
            }
        }
        return keys;
    }

    private String extractV2TaskId(String resp) {
        try {
            JSONObject obj = JSONUtil.parseObj(resp);
            String taskId = obj.getStr("task_id");
            if (taskId != null && !taskId.isBlank()) {
                return taskId;
            }
            JSONObject task = obj.getJSONObject("task");
            return task != null ? task.getStr("id") : null;
        } catch (Exception e) {
            return null;
        }
    }

    /**
     * V2 Key 级失败：HTTP 401/402/403/429，或 HTTP 200/400 + error.type=authorized_error、
     * 消息含 1004/1008、余额或限流提示。
     */
    private boolean isV2KeyFailure(ApiResponse resp) {
        if (resp == null) {
            return false;
        }
        int status = resp.status();
        if (status == 401 || status == 402 || status == 403 || status == 429) {
            return true;
        }
        try {
            JSONObject error = JSONUtil.parseObj(resp.body()).getJSONObject("error");
            if (error == null) {
                return false;
            }
            String type = error.getStr("type", "");
            String message = error.getStr("message", "");
            String lower = message.toLowerCase(Locale.ROOT);
            return "authorized_error".equalsIgnoreCase(type)
                    || message.contains("(1004)")
                    || message.contains("(1008)")
                    || lower.contains("login fail")
                    || lower.contains("insufficient balance")
                    || lower.contains("quota")
                    || lower.contains("rate limit");
        } catch (Exception e) {
            return false;
        }
    }

    private boolean isNotFound(String body) {
        try {
            JSONObject error = JSONUtil.parseObj(body).getJSONObject("error");
            return error != null && error.getStr("type", "").toLowerCase(Locale.ROOT).contains("not_found");
        } catch (Exception e) {
            return false;
        }
    }

    /** 从 V2 错误体解析可读信息，避免把整段 JSON 直接抛给用户。 */
    private String v2ErrorMessage(String body, int status) {
        if (body != null && !body.isBlank()) {
            try {
                JSONObject error = JSONUtil.parseObj(body).getJSONObject("error");
                if (error != null) {
                    String message = error.getStr("message");
                    if (message != null && !message.isBlank()) {
                        return message;
                    }
                }
            } catch (Exception ignored) {
            }
            return body.length() > 300 ? body.substring(0, 300) : body;
        }
        return "HTTP " + status;
    }

    private int normalizeH3Duration(String model, Integer duration) {
        int d = duration != null && duration > 0 ? duration : 6;
        if (isH3Max(model) && d < 5) {
            d = 5;
        }
        if (d < H3_MIN_DURATION) {
            d = H3_MIN_DURATION;
        }
        if (d > H3_MAX_DURATION) {
            d = H3_MAX_DURATION;
        }
        return d;
    }

    /** 分辨率支持 480P/768P/2K，也兼容前端历史传的 1080x1920 等尺寸；Lite/Highspeed/Max 不支持 2K。 */
    private String normalizeH3Resolution(String model, String resolutionOrSize) {
        String raw = resolutionOrSize == null ? "" : resolutionOrSize.trim();
        String resolution;
        if ("480P".equalsIgnoreCase(raw)) {
            resolution = "480P";
        } else if ("768P".equalsIgnoreCase(raw)) {
            resolution = "768P";
        } else if ("2K".equalsIgnoreCase(raw)) {
            resolution = "2K";
        } else if (raw.contains("720")) {
            resolution = "480P";
        } else if (raw.contains("2048") || raw.contains("2160")) {
            resolution = "2K";
        } else {
            resolution = "768P";
        }
        if (!supports2K(model) && "2K".equals(resolution)) {
            resolution = "768P";
        }
        return resolution;
    }

    private String normalizeH3Ratio(String aspectRatio) {
        String ar = aspectRatio == null ? "" : aspectRatio.trim().replace('/', ':');
        switch (ar) {
            case "21:9":
            case "16:9":
            case "4:3":
            case "1:1":
            case "3:4":
            case "9:16":
                return ar;
            default:
                // 文生视频 ratio 必填且不能为 adaptive
                return "16:9";
        }
    }

    private boolean supports2K(String model) {
        String m = model == null ? "" : model.toLowerCase(Locale.ROOT);
        return !m.contains("lite") && !m.contains("highspeed") && !m.contains("-max") && !m.contains("_max");
    }

    /** 管理后台可能以 code（minimax-h3-lite）或 modelName（MiniMax-H3-Lite）调用，统一成官方模型名。 */
    private String canonicalH3ModelName(String model) {
        String m = model == null ? "" : model.trim();
        String lower = m.toLowerCase(Locale.ROOT);
        if (lower.contains("highspeed")) {
            return "MiniMax-H3-Highspeed";
        }
        if (lower.contains("lite")) {
            return "MiniMax-H3-Lite";
        }
        if (lower.contains("-max") || lower.contains("_max")) {
            return "MiniMax-H3-Max";
        }
        if (lower.contains("minimax-h3") || lower.contains("minimax_h3")) {
            return "MiniMax-H3";
        }
        return m;
    }

    private boolean isH3Max(String model) {
        return model != null && model.toLowerCase(Locale.ROOT).contains("-max");
    }

    public String generateImage(String prompt) {
        return generateImage(prompt, ImageGenParams.defaults());
    }

    public String generateImage(String prompt, ImageGenParams params) {
        return generateImage(prompt, params, null);
    }

    public String generateImage(String prompt, ImageGenParams params, String referenceImage) {
        ImageGenParams p = (params != null ? params : ImageGenParams.defaults()).normalized();
        JSONObject body = new JSONObject();
        body.set("model", p.getModel());
        body.set("prompt", prompt);
        body.set("response_format", "url");
        body.set("aspect_ratio", p.getAspectRatio());
        body.set("n", p.getN());
        // 关闭 AIGC 角标水印，避免成图出现平台标识
        body.set("aigc_watermark", false);
        if (ImageGenParams.LIVE_MODEL.equals(p.getModel())
                && p.getStyle() != null && !p.getStyle().isBlank()) {
            JSONObject style = new JSONObject();
            style.set("style_type", p.getStyle());
            style.set("style_weight", 0.8);
            body.set("style", style);
        }
        if (referenceImage != null && !referenceImage.isBlank()) {
            JSONArray subjectRef = new JSONArray();
            JSONObject ref = new JSONObject();
            ref.set("type", "character");
            ref.set("image_file", referenceImage.trim());
            subjectRef.add(ref);
            body.set("subject_reference", subjectRef);
        }
        List<String> keys = enabledKeys(PROVIDER_IMAGE);
        if (keys == null || keys.isEmpty()) {
            throw new BusinessException(500,
                    "未配置 MiniMax API Key：请在管理后台「API密钥」新增 provider=minimax_image 的启用 Key");
        }
        BusinessException lastError = null;
        for (int i = 0; i < keys.size(); i++) {
            String key = keys.get(i) == null ? null : keys.get(i).trim();
            try {
                String resp = doPost(IMAGE_URL, jsonHeaders(key), body.toString(),
                        httpClientConfig.getConnectTimeout(), httpClientConfig.getReadTimeout());
                if (isKeyLevelFailure(resp)) {
                    lastError = new BusinessException(500, "MiniMax图片生成失败: " + v2ErrorMessage(resp, 200));
                    logKeyRetry("MiniMax图片生成", i, keys.size(), key);
                    continue;
                }
                return resp;
            } catch (BusinessException e) {
                if (!isKeyLevelError(e.getMessage())) {
                    throw e;
                }
                lastError = e;
                logKeyRetry("MiniMax图片生成", i, keys.size(), key);
            }
        }
        throw new BusinessException(500, "MiniMax图片生成调用失败：已尝试 " + keys.size()
                + " 个 minimax_image Key 均不可用（鉴权失败/余额不足/限流）"
                + (lastError != null ? "，最后错误: " + lastError.getMessage() : "")
                + "，请到管理后台「API密钥」检查 Key 是否正确、启用且余额充足");
    }
}
