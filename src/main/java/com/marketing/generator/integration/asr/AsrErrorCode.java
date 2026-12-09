package com.marketing.generator.integration.asr;

/**
 * ASR 统一错误码。供应商私有错误必须在适配器内映射到该枚举，
 * 业务层与前端只识别这里的编码。
 */
public enum AsrErrorCode {

    INVALID_AUDIO("ASR_INVALID_AUDIO", "音频无效或无法解码", false, 400),
    UNSUPPORTED_FORMAT("ASR_UNSUPPORTED_FORMAT", "音频格式仅支持 wav 和 mp3", false, 400),
    AUDIO_TOO_LARGE("ASR_AUDIO_TOO_LARGE", "音频过长或超过大小限制", false, 400),
    NO_SPEECH("ASR_NO_SPEECH", "未检测到有效语音，请重新录制", false, 400),
    RATE_LIMITED("ASR_RATE_LIMITED", "请求过于频繁，请稍后再试", true, 429),
    UPSTREAM_AUTH("ASR_UPSTREAM_AUTH", "语音识别服务暂不可用", false, 502),
    UPSTREAM_TIMEOUT("ASR_UPSTREAM_TIMEOUT", "语音识别超时，请重试", true, 504),
    UPSTREAM_ERROR("ASR_UPSTREAM_ERROR", "语音识别失败，请重试", true, 502),
    TIMEOUT("ASR_TIMEOUT", "语音识别超时，请重试", true, 504),
    CANCELLED("ASR_CANCELLED", "已取消", false, 400),
    INTERNAL("ASR_INTERNAL", "系统繁忙，请稍后再试", true, 500);

    private final String code;
    private final String defaultMessage;
    private final boolean retryable;
    private final int httpStatus;

    AsrErrorCode(String code, String defaultMessage, boolean retryable, int httpStatus) {
        this.code = code;
        this.defaultMessage = defaultMessage;
        this.retryable = retryable;
        this.httpStatus = httpStatus;
    }

    public String code() {
        return code;
    }

    public String defaultMessage() {
        return defaultMessage;
    }

    public boolean retryable() {
        return retryable;
    }

    public int httpStatus() {
        return httpStatus;
    }
}
