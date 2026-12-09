package com.marketing.generator.integration.aitoearn;

import org.springframework.stereotype.Service;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * AiToEarn AI 生成服务
 * <p>
 * 调用 AiToEarn 统一接口完成文本/图片/视频生成。
 */
@Service
public class AitoEarnGenerateService {

    private static final String PATH_GENERATE_TEXT = "/generate/text";
    private static final String PATH_GENERATE_IMAGE = "/generate/image";
    private static final String PATH_GENERATE_VIDEO = "/generate/video";

    private final AitoEarnClient client;

    public AitoEarnGenerateService(AitoEarnClient client) {
        this.client = client;
    }

    /**
     * 生成文本
     *
     * @param prompt  生成提示词
     * @param params  附加参数（model/temperature/maxTokens 等）
     * @param userId  用户 ID
     * @return AiToEarn 返回的 data 字段（JSON 字符串）
     */
    public String generateText(String prompt, Map<String, Object> params, Long userId) {
        return doGenerate(PATH_GENERATE_TEXT, prompt, params, userId);
    }

    /**
     * 生成图片
     *
     * @param prompt  生成提示词
     * @param params  附加参数（model/size/count 等）
     * @param userId  用户 ID
     * @return AiToEarn 返回的 data 字段（通常含 imageUrl 列表）
     */
    public String generateImage(String prompt, Map<String, Object> params, Long userId) {
        return doGenerate(PATH_GENERATE_IMAGE, prompt, params, userId);
    }

    /**
     * 生成视频
     *
     * @param prompt  生成提示词
     * @param params  附加参数（model/duration/fps 等）
     * @param userId  用户 ID
     * @return AiToEarn 返回的 data 字段（通常含 videoUrl 或 taskId 用于异步轮询）
     */
    public String generateVideo(String prompt, Map<String, Object> params, Long userId) {
        return doGenerate(PATH_GENERATE_VIDEO, prompt, params, userId);
    }

    private String doGenerate(String path, String prompt, Map<String, Object> params, Long userId) {
        if (prompt == null || prompt.isEmpty()) {
            throw new com.marketing.generator.common.BusinessException(400, "prompt 不能为空");
        }
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("prompt", prompt);
        if (params != null) {
            body.putAll(params);
        }
        if (userId != null) {
            body.put("userId", userId);
        }
        String resp = client.post(path, body, userId);
        return client.parseData(resp);
    }
}
