package com.marketing.generator.integration.asr;

/**
 * ASR 统一异常。detail 用于日志与客户端错误提示，
 * 上游敏感信息不应直接透传给前端。
 */
public class AsrException extends RuntimeException {

    private final AsrErrorCode errorCode;

    public AsrException(AsrErrorCode errorCode) {
        this(errorCode, errorCode.defaultMessage());
    }

    public AsrException(AsrErrorCode errorCode, String detail) {
        super(detail == null || detail.isBlank() ? errorCode.defaultMessage() : detail);
        this.errorCode = errorCode;
    }

    public AsrErrorCode errorCode() {
        return errorCode;
    }
}
