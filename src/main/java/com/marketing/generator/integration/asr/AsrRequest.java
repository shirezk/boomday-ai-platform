package com.marketing.generator.integration.asr;

import java.nio.file.Path;
import java.util.function.BooleanSupplier;

/**
 * 单次语音识别请求。
 *
 * @param audioFile  服务端临时音频文件
 * @param mimeType   audio/wav 或 audio/mpeg
 * @param language   auto/zh/en
 * @param durationMs 音频时长，未知时传 0
 * @param userId     用户 ID，用于日志追踪
 * @param taskId     任务 ID，用于日志追踪
 * @param cancelled  取消信号，供应商在长流读取过程中应定期检查
 */
public record AsrRequest(
        Path audioFile,
        String mimeType,
        String language,
        long durationMs,
        Long userId,
        Long taskId,
        BooleanSupplier cancelled) {

    public boolean isCancelled() {
        return cancelled != null && cancelled.getAsBoolean();
    }
}
