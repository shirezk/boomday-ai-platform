package com.marketing.generator.integration.asr;

/**
 * 流式识别增量回调。
 */
@FunctionalInterface
public interface AsrDeltaListener {

    void onDelta(AsrDelta delta);
}
