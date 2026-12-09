package com.marketing.generator.integration.asr;

/**
 * 实时音频帧会话。未来接入 WebSocket/本地流式模型时实现。
 */
public interface RealtimeAsrSession extends AutoCloseable {

    /** 写入一帧 PCM 数据。 */
    void write(byte[] pcmFrame);

    /** 结束音频输入，等待最终结果。 */
    void finish();

    @Override
    void close();
}
