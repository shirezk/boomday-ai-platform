package com.marketing.generator.service;

import com.marketing.generator.dto.RecognitionResult;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

/**
 * 语音识别业务编排：权限之外的校验、积分、任务、供应商调用与 SSE 推送。
 */
public interface AsrService {

    /**
     * 文件式同步识别，保持现有 /api/voice/asr 契约。
     */
    RecognitionResult recognize(Long userId, MultipartFile audioFile, String language);

    /**
     * 单句流式识别：通过 SSE 推送 delta/final/error。
     * 前置校验失败直接抛 BusinessException，由全局异常处理器返回 JSON。
     */
    void streamRecognize(Long userId, MultipartFile audioFile, String language,
                         Long durationMs, SseEmitter emitter);
}
