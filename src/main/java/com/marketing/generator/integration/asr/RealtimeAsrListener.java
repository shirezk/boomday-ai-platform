package com.marketing.generator.integration.asr;

/**
 * 实时帧流回调。partial 为说话过程中的临时文本，final 为最终结果。
 */
public interface RealtimeAsrListener {

    void onPartial(String text);

    void onFinal(AsrResult result);

    void onError(AsrErrorCode code, String message);
}
