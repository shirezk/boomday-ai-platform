package com.marketing.generator.integration.asr;

import java.util.Set;

/**
 * ASR 供应能力声明。上层据此判断是否支持流式、帧流、格式与大小限制，
 * 不依赖具体供应商实现。
 */
public record AsrCapabilities(
        boolean textStreaming,
        boolean realtimeFrames,
        boolean partialResults,
        Set<String> formats,
        long maxAudioBytes,
        Set<String> languages) {
}
