package com.marketing.generator.dto;

import com.marketing.generator.entity.SysLlmModel;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Data
@Schema(description = "用户可用LLM模型选项")
public class LlmModelOptionVO {

    /** 纯小写技术标识（如 zhipu_video、cogvideox-2），不适合直接展示给用户 */
    private static final Pattern TECHNICAL_NAME = Pattern.compile("^[a-z0-9][a-z0-9_.:-]*$");

    private static final Pattern VERSION_PATTERN = Pattern.compile("(\\d+(?:\\.\\d+)?)");

    private static final Pattern VARIANT_PATTERN = Pattern.compile(
            "(?<![a-z])(pro|flash|mini|max|plus|turbo|air|lite|ultra|fast)(?![a-z])",
            Pattern.CASE_INSENSITIVE);

    @Schema(description = "主键ID", example = "1")
    private Long id;

    @Schema(description = "模型编码(唯一)", example = "deepseek-chat")
    private String code;

    @Schema(description = "模型名称", example = "DeepSeek对话模型")
    private String name;

    @Schema(description = "API Key provider", example = "deepseek")
    private String provider;

    @Schema(description = "厂商展示名", example = "MiniMax")
    private String vendorName;

    @Schema(description = "实际模型名", example = "deepseek-chat")
    private String modelName;

    @Schema(description = "模型类型: text/tts/asr/voice_clone/voice_design/image/video", example = "text")
    private String modelType;

    @Schema(description = "积分消耗", example = "10")
    private Integer pointsCost;

    @Schema(description = "视频时长限制(秒)", example = "10")
    private Integer videoDuration;

    @Schema(description = "视频宽高比", example = "9:16")
    private String videoAspectRatio;

    @Schema(description = "视频默认画质: speed/quality", example = "speed")
    private String videoQualityDefault;

    @Schema(description = "视频画质可选项(逗号分隔)", example = "speed,quality")
    private String videoQualityOptions;

    @Schema(description = "视频默认帧率", example = "30")
    private Integer videoFpsDefault;

    @Schema(description = "视频帧率可选项(逗号分隔)", example = "30,60")
    private String videoFpsOptions;

    @Schema(description = "视频默认分辨率", example = "1920x1080")
    private String videoSizeDefault;

    @Schema(description = "视频分辨率可选项(逗号分隔)", example = "1280x720,1920x1080")
    private String videoSizeOptions;

    @Schema(description = "视频默认是否生成AI音效: 0/1", example = "0")
    private Integer videoAudioDefault;

    @Schema(description = "是否支持AI音效: 0/1", example = "1")
    private Integer videoAudioSupported;

    @Schema(description = "是否支持首帧图生视频: 0/1", example = "1")
    private Integer videoI2vSupported;

    @Schema(description = "是否支持尾帧: 0/1", example = "0")
    private Integer videoLastFrameSupported;

    @Schema(description = "单条成片建议最大镜头数", example = "6")
    private Integer videoMaxShots;

    @Schema(description = "能力扩展JSON")
    private String videoCapabilitiesJson;

    @Schema(description = "排序", example = "1")
    private Integer sortOrder;

    public static LlmModelOptionVO from(SysLlmModel entity) {
        LlmModelOptionVO vo = new LlmModelOptionVO();
        vo.setId(entity.getId());
        vo.setCode(entity.getCode());
        vo.setName(displayName(entity));
        vo.setProvider(entity.getProvider());
        vo.setVendorName(displayVendorName(entity));
        vo.setModelName(entity.getModelName());
        vo.setModelType(entity.getModelType());
        vo.setPointsCost(entity.getPointsCost());
        vo.setVideoDuration(entity.getVideoDuration());
        vo.setVideoAspectRatio(entity.getVideoAspectRatio());
        vo.setVideoQualityDefault(entity.getVideoQualityDefault());
        vo.setVideoQualityOptions(entity.getVideoQualityOptions());
        vo.setVideoFpsDefault(entity.getVideoFpsDefault());
        vo.setVideoFpsOptions(entity.getVideoFpsOptions());
        vo.setVideoSizeDefault(entity.getVideoSizeDefault());
        vo.setVideoSizeOptions(entity.getVideoSizeOptions());
        vo.setVideoAudioDefault(entity.getVideoAudioDefault());
        vo.setVideoAudioSupported(entity.getVideoAudioSupported());
        vo.setVideoI2vSupported(entity.getVideoI2vSupported());
        vo.setVideoLastFrameSupported(entity.getVideoLastFrameSupported());
        vo.setVideoMaxShots(entity.getVideoMaxShots());
        vo.setVideoCapabilitiesJson(entity.getVideoCapabilitiesJson());
        vo.setSortOrder(entity.getSortOrder());
        return vo;
    }

    /**
     * 用户端展示名：管理员已填写友好名称时原样使用，否则根据模型名自动生成中文名称，
     * 避免把 zhipu_video、cogvideox-2 这类技术标识直接展示给用户。
     */
    private static String displayName(SysLlmModel entity) {
        String raw = trimToNull(entity.getName());
        if (raw != null && !isTechnicalName(raw)) {
            return raw;
        }
        String model = firstNonBlank(entity.getModelName(), entity.getCode(), raw);
        String family = familyName(model);
        String version = versionOf(model);
        String variant = variantOf(model);
        String typeLabel = typeLabel(entity.getModelType());

        StringBuilder name = new StringBuilder();
        if (family != null) {
            name.append(family);
        }
        if (version != null) {
            appendPart(name, version);
        }
        if (variant != null) {
            appendPart(name, variant);
        }
        if (name.length() == 0) {
            if (raw == null) {
                return typeLabel;
            }
            // 无法识别的自定义模型，保留原始名称，仅补充类型
            name.append(raw);
        }
        appendPart(name, typeLabel);
        return name.toString();
    }

    private static String displayVendorName(SysLlmModel entity) {
        String raw = trimToNull(entity.getVendorName());
        if (raw != null && !isTechnicalName(raw)) {
            return raw;
        }
        String provider = trimToNull(entity.getProvider());
        if (provider == null) {
            return raw;
        }
        String mapped = vendorFromProvider(provider);
        return mapped != null ? mapped : provider;
    }

    private static void appendPart(StringBuilder sb, String part) {
        if (sb.length() > 0) {
            sb.append(' ');
        }
        sb.append(part);
    }

    private static boolean isTechnicalName(String value) {
        return TECHNICAL_NAME.matcher(value).matches();
    }

    private static String familyName(String model) {
        if (model == null) {
            return null;
        }
        String lower = model.toLowerCase(Locale.ROOT);
        if (lower.contains("cogvideo")) {
            return "CogVideoX";
        }
        if (lower.contains("cogview")) {
            return "CogView";
        }
        if (lower.contains("hailuo") || lower.contains("video-01") || lower.contains("video-1")) {
            return "海螺";
        }
        if (lower.contains("deepseek")) {
            return "DeepSeek";
        }
        if (lower.contains("minimax") || lower.contains("abab")) {
            return "MiniMax";
        }
        if (lower.contains("mimo")) {
            return "MiMo";
        }
        if (lower.contains("glm")) {
            return "GLM";
        }
        if (lower.contains("qwen")) {
            return "通义千问";
        }
        if (lower.contains("wanx") || lower.startsWith("wan")) {
            return "通义万相";
        }
        if (lower.contains("seedream") || lower.contains("seedance") || lower.contains("doubao")) {
            return "豆包";
        }
        if (lower.contains("gpt")) {
            return "GPT";
        }
        if (lower.contains("claude")) {
            return "Claude";
        }
        if (lower.contains("gemini")) {
            return "Gemini";
        }
        if (lower.contains("zhipu")) {
            return "智谱";
        }
        return null;
    }

    private static String vendorFromProvider(String provider) {
        String lower = provider.toLowerCase(Locale.ROOT);
        if (lower.startsWith("deepseek")) {
            return "DeepSeek";
        }
        if (lower.startsWith("minimax") || lower.startsWith("hailuo")) {
            return "MiniMax";
        }
        if (lower.startsWith("zhipu") || lower.startsWith("glm")) {
            return "智谱";
        }
        if (lower.startsWith("xiaomi") || lower.startsWith("mimo")) {
            return "小米";
        }
        if (lower.startsWith("qwen") || lower.startsWith("dashscope") || lower.startsWith("aliyun")) {
            return "通义千问";
        }
        if (lower.startsWith("volcengine") || lower.startsWith("doubao") || lower.startsWith("ark")) {
            return "火山引擎";
        }
        if (lower.startsWith("openai") || lower.startsWith("gpt")) {
            return "OpenAI";
        }
        if (lower.startsWith("anthropic") || lower.startsWith("claude")) {
            return "Anthropic";
        }
        if (lower.startsWith("google") || lower.startsWith("gemini")) {
            return "Google";
        }
        return null;
    }

    private static String versionOf(String model) {
        if (model == null) {
            return null;
        }
        Matcher matcher = VERSION_PATTERN.matcher(model);
        if (!matcher.find()) {
            return null;
        }
        String value = matcher.group(1);
        if (value.length() > 1 && value.charAt(0) == '0' && value.charAt(1) != '.') {
            int index = 0;
            while (index < value.length() - 1 && value.charAt(index) == '0') {
                index++;
            }
            value = value.substring(index);
        }
        return value;
    }

    private static String variantOf(String model) {
        if (model == null) {
            return null;
        }
        Matcher matcher = VARIANT_PATTERN.matcher(model);
        if (!matcher.find()) {
            return null;
        }
        String value = matcher.group(1).toLowerCase(Locale.ROOT);
        return Character.toUpperCase(value.charAt(0)) + value.substring(1);
    }

    private static String typeLabel(String modelType) {
        if (modelType == null) {
            return "模型";
        }
        switch (modelType) {
            case "text":
                return "对话模型";
            case "image":
                return "图片模型";
            case "video":
                return "视频模型";
            case "tts":
                return "语音合成模型";
            case "asr":
                return "语音识别模型";
            case "voice_clone":
                return "声音克隆模型";
            case "voice_design":
                return "音色设计模型";
            case "embedding":
                return "向量模型";
            case "multimodal":
                return "多模态模型";
            default:
                return "模型";
        }
    }

    private static String firstNonBlank(String... values) {
        for (String value : values) {
            String trimmed = trimToNull(value);
            if (trimmed != null) {
                return trimmed;
            }
        }
        return null;
    }

    private static String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}
