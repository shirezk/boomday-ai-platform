package com.marketing.generator.integration.asr;

/**
 * 单次语音识别结果。
 */
public record AsrResult(
        String text,
        String provider,
        String model,
        long durationMs,
        long latencyMs,
        long firstDeltaMs) {
}
