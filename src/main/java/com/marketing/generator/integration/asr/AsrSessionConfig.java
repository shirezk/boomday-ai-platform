package com.marketing.generator.integration.asr;

/**
 * 实时帧流会话参数，阶段一仅作为扩展点定义。
 */
public record AsrSessionConfig(int sampleRate, int channels, String language) {
}
