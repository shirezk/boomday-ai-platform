package com.marketing.generator.integration.asr;

/**
 * 语音识别供应商 SPI。
 * 业务层只依赖该接口，新增/切换供应商不需要修改 Controller 或对话链路。
 */
public interface AsrProvider {

    /** 供应商编码，对应配置 app.voice.asr.provider。 */
    String provider();

    /** 能力声明。 */
    AsrCapabilities capabilities();

    /** 同步识别：整段音频一次返回。 */
    AsrResult recognize(AsrRequest request);

    /** 流式识别：逐段回调增量文本，最终文本由增量拼接得到。 */
    void streamRecognize(AsrRequest request, AsrDeltaListener listener);

    /**
     * 实时帧流会话扩展点。阶段一 MiMo 不支持，默认抛出异常。
     * 未来 WebSocket/FunASR 供应商实现该方法即可接入，业务层无需修改。
     */
    default RealtimeAsrSession openRealtimeSession(AsrSessionConfig config,
                                                   RealtimeAsrListener listener) {
        throw new UnsupportedOperationException(provider() + " 不支持实时音频帧流");
    }
}
