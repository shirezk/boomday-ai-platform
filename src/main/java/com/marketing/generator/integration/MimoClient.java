package com.marketing.generator.integration;

import cn.hutool.http.HttpRequest;
import cn.hutool.http.HttpResponse;
import cn.hutool.json.JSONArray;
import cn.hutool.json.JSONObject;
import cn.hutool.json.JSONUtil;
import com.marketing.generator.common.BusinessException;
import com.marketing.generator.config.HttpClientConfig;
import com.marketing.generator.config.StorageProperties;
import com.marketing.generator.service.ApiKeyService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.Base64;
import java.util.Map;
import java.util.UUID;

@Slf4j
@Component
public class MimoClient extends AbstractApiClient {

    private static final String CHAT_URL = "https://api.minimaxi.com/v1/text/chatcompletion_v2";
    private static final String TTS_URL = "https://api.xiaomimimo.com/v1/chat/completions";
    // MiniMax 文本对话使用 minimax_llm 的 Key（api.minimaxi.com）
    // 小米 MiMo TTS 使用 xiaomi_mimo 的 Key（api.xiaomimimo.com）
    private static final String CHAT_PROVIDER = "minimax_llm";
    private static final String TTS_PROVIDER = "xiaomi_mimo";
    public static final String MODEL = "abab6.5s-chat";

    /** MiMo TTS 三模型 */
    public static final String MODEL_TTS_PRESET = "mimo-v2.5-tts";
    public static final String MODEL_TTS_VOICEDESIGN = "mimo-v2.5-tts-voicedesign";
    public static final String MODEL_TTS_VOICECLONE = "mimo-v2.5-tts-voiceclone";

    private static final DateTimeFormatter DATE_FMT = DateTimeFormatter.ofPattern("yyyyMMdd");

    private final StorageProperties storageProperties;

    public MimoClient(ApiKeyService apiKeyService, HttpClientConfig httpClientConfig,
                      StorageProperties storageProperties) {
        super(apiKeyService, httpClientConfig);
        this.storageProperties = storageProperties;
    }

    public String chat(String model, String systemPrompt, String userPrompt) {
        JSONObject body = new JSONObject();
        body.set("model", model);
        JSONArray messages = new JSONArray();
        JSONObject system = new JSONObject();
        system.set("role", "system");
        system.set("content", systemPrompt);
        JSONObject user = new JSONObject();
        user.set("role", "user");
        user.set("content", userPrompt);
        messages.add(system);
        messages.add(user);
        body.set("messages", messages);

        Map<String, String> headers = jsonHeaders(getApiKey(CHAT_PROVIDER));
        String resp = doPost(CHAT_URL, headers, body.toString(),
                httpClientConfig.getConnectTimeout(), httpClientConfig.getReadTimeout());
        return parseContent(resp);
    }

    public String chat(String systemPrompt, String userPrompt) {
        return chat(MODEL, systemPrompt, userPrompt);
    }

    /**
     * 文本转语音（调用小米 MiMo TTS API，支持三种模型）
     *
     * @param text              待合成文本
     * @param voiceId           音色ID（preset 模型必填；voicedesign 可不传；voiceclone 传参考音频复刻的voiceId）
     * @param model             TTS模型: mimo-v2.5-tts / mimo-v2.5-tts-voicedesign / mimo-v2.5-tts-voiceclone
     * @param voiceDescription  音色描述（voicedesign 模型必填）
     * @param sampleAudioBase64 参考音频Base64（voiceclone 模型必填）
     * @param params            附加参数: speed(0.5-2.0) pitch(0.5-2.0) volume(0-100)
     * @return 生成音频文件的访问URL(以 accessPrefix 开头)
     */
    public String synthesizeSpeech(String text, String voiceId, String model,
                                   String voiceDescription, String sampleAudioBase64,
                                   Map<String, Object> params) {
        if (text == null || text.isBlank()) {
            throw new BusinessException(400, "合成文本不能为空");
        }
        // 确定模型，默认预置音色
        String useModel = (model == null || model.isBlank()) ? MODEL_TTS_PRESET : model;
        boolean isPreset = MODEL_TTS_PRESET.equals(useModel);
        boolean isVoiceDesign = MODEL_TTS_VOICEDESIGN.equals(useModel);
        boolean isVoiceClone = MODEL_TTS_VOICECLONE.equals(useModel);
        if (!isPreset && !isVoiceDesign && !isVoiceClone) {
            throw new BusinessException(400, "不支持的TTS模型: " + useModel
                    + "，可选: " + MODEL_TTS_PRESET + " / " + MODEL_TTS_VOICEDESIGN + " / " + MODEL_TTS_VOICECLONE);
        }
        // preset/voiceclone 需要 voiceId
        if ((isPreset || isVoiceClone) && (voiceId == null || voiceId.isBlank())) {
            throw new BusinessException(400, "voiceId 不能为空（" + useModel + " 模型需要指定音色）");
        }
        // voicedesign 需要 voiceDescription
        if (isVoiceDesign && (voiceDescription == null || voiceDescription.isBlank())) {
            throw new BusinessException(400, "voiceDescription 不能为空（文本设计音色模型需要音色描述）");
        }
        // voiceclone 需要 sampleAudioBase64
        if (isVoiceClone && (sampleAudioBase64 == null || sampleAudioBase64.isBlank())) {
            throw new BusinessException(400, "sampleAudioBase64 不能为空（音频复刻模型需要参考音频）");
        }

        String date = LocalDate.now().format(DATE_FMT);
        String filename = UUID.randomUUID().toString().replace("-", "") + ".wav";
        Path targetDir = Paths.get(storageProperties.getUploadDir(), "voice", date);
        try {
            Files.createDirectories(targetDir);
        } catch (Exception e) {
            throw new BusinessException(500, "创建音频目录失败: " + e.getMessage());
        }
        Path targetFile = targetDir.resolve(filename);

        // 构造 MiMo TTS 请求（OpenAI 兼容格式）
        JSONObject body = new JSONObject();
        body.set("model", useModel);
        JSONArray messages = new JSONArray();

        if (isVoiceDesign) {
            // voicedesign: user message = 音色描述（必填）
            JSONObject userMsg = new JSONObject();
            userMsg.set("role", "user");
            userMsg.set("content", voiceDescription);
            messages.add(userMsg);
        } else {
            // preset / voiceclone: user message = 风格指令（可选，基于 speed/pitch/volume）
            String styleInstruction = buildStyleInstruction(params);
            if (styleInstruction != null && !styleInstruction.isBlank()) {
                JSONObject userMsg = new JSONObject();
                userMsg.set("role", "user");
                userMsg.set("content", styleInstruction);
                messages.add(userMsg);
            }
        }

        // assistant message: 要合成的文本（voicedesign 在 optimize_text_preview=true 时可不传，这里统一传）
        JSONObject assistantMsg = new JSONObject();
        assistantMsg.set("role", "assistant");
        assistantMsg.set("content", text);
        messages.add(assistantMsg);
        body.set("messages", messages);

        // audio 参数
        JSONObject audio = new JSONObject();
        audio.set("format", "wav");
        if (isVoiceDesign) {
            // voicedesign: 不指定 voice，启用文本润色预览
            audio.set("optimize_text_preview", true);
        } else {
            // preset / voiceclone: 指定 voice
            audio.set("voice", voiceId);
        }
        body.set("audio", audio);

        // voiceclone: 附加参考音频
        if (isVoiceClone) {
            audio.set("voice_data", sampleAudioBase64);
        }

        // 调用 MiMo API：注意认证头是 api-key，不是 Authorization: Bearer
        String apiKey = getApiKey(TTS_PROVIDER);
        if (apiKey == null || apiKey.isEmpty()) {
            throw new BusinessException(500, "未获取到 xiaomi_mimo API Key，无法调用 MiMo TTS");
        }
        try {
            HttpRequest request = HttpRequest.post(TTS_URL)
                    .header("api-key", apiKey)
                    .header("Content-Type", "application/json")
                    .body(body.toString())
                    .setConnectionTimeout(httpClientConfig.getConnectTimeout())
                    .setReadTimeout(httpClientConfig.getReadTimeout());
            try (HttpResponse response = request.execute()) {
                if (!response.isOk()) {
                    throw new BusinessException(500, "MiMo TTS 调用失败: HTTP " + response.getStatus()
                            + ": " + truncate(response.body()));
                }
                byte[] audioBytes = parseAudioFromResponse(response.body());
                Files.write(targetFile, audioBytes);
            }
        } catch (BusinessException e) {
            throw e;
        } catch (Exception e) {
            throw new BusinessException(500, "MiMo TTS 调用异常: " + e.getClass().getSimpleName()
                    + ": " + e.getMessage());
        }

        String access = joinUrl(storageProperties.getAccessPrefix(), "voice", date, filename);
        log.info("TTS 合成完成 model={} voiceId={} textLen={} -> {}", useModel, voiceId, text.length(), access);
        return access;
    }

    /**
     * 基于 speed/pitch/volume 参数构造自然语言风格指令
     *
     * @param params 附加参数
     * @return 风格指令字符串；若没有有效参数则返回 null
     */
    private String buildStyleInstruction(Map<String, Object> params) {
        if (params == null || params.isEmpty()) {
            return null;
        }
        StringBuilder sb = new StringBuilder();
        Object speed = params.get("speed");
        Object pitch = params.get("pitch");
        Object volume = params.get("volume");
        if (speed != null) {
            try {
                double s = Double.parseDouble(String.valueOf(speed));
                if (s > 1.2) sb.append("语速偏快，");
                else if (s < 0.8) sb.append("语速偏慢，");
            } catch (NumberFormatException ignore) {
                // 忽略无法解析的参数
            }
        }
        if (pitch != null) {
            try {
                double p = Double.parseDouble(String.valueOf(pitch));
                if (p > 1.2) sb.append("音调上扬，");
                else if (p < 0.8) sb.append("音调低沉，");
            } catch (NumberFormatException ignore) {
                // 忽略无法解析的参数
            }
        }
        if (volume != null) {
            try {
                int v = Integer.parseInt(String.valueOf(volume));
                if (v > 80) sb.append("声音洪亮，");
                else if (v < 40) sb.append("声音轻柔，");
            } catch (NumberFormatException ignore) {
                // 忽略无法解析的参数
            }
        }
        if (sb.length() == 0) {
            return null;
        }
        // 去掉末尾逗号
        return sb.substring(0, sb.length() - 1);
    }

    /**
     * 从 MiMo API 响应解析 base64 音频数据
     *
     * @param resp API 响应 JSON 字符串
     * @return 解码后的音频二进制数据
     */
    private byte[] parseAudioFromResponse(String resp) {
        JSONObject obj = JSONUtil.parseObj(resp);
        JSONArray choices = obj.getJSONArray("choices");
        if (choices == null || choices.isEmpty()) {
            throw new BusinessException(500, "MiMo TTS 返回无 choices: " + truncate(resp));
        }
        JSONObject message = choices.getJSONObject(0).getJSONObject("message");
        if (message == null) {
            throw new BusinessException(500, "MiMo TTS 返回无 message: " + truncate(resp));
        }
        JSONObject audio = message.getJSONObject("audio");
        if (audio == null) {
            throw new BusinessException(500, "MiMo TTS 返回无 audio: " + truncate(resp));
        }
        String base64Data = audio.getStr("data");
        if (base64Data == null || base64Data.isEmpty()) {
            throw new BusinessException(500, "MiMo TTS 返回无 audio data");
        }
        return Base64.getDecoder().decode(base64Data);
    }

    /**
     * 截断字符串，用于错误信息展示（最大 500 字符）
     */
    private String truncate(String s) {
        if (s == null) {
            return "";
        }
        return s.length() > 500 ? s.substring(0, 500) : s;
    }

    private String joinUrl(String... parts) {
        StringBuilder sb = new StringBuilder();
        for (String part : parts) {
            if (part == null || part.isBlank()) continue;
            String seg = part;
            if (sb.length() > 0) {
                if (sb.charAt(sb.length() - 1) == '/') sb.setLength(sb.length() - 1);
                if (!seg.startsWith("/")) seg = "/" + seg;
            }
            sb.append(seg);
        }
        return sb.toString();
    }

    private String getApiKeyWithFallback() {
        // 兼容旧调用：TTS 用 xiaomi_mimo Key
        return getApiKey(TTS_PROVIDER);
    }
}
