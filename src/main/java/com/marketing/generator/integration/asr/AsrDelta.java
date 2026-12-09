package com.marketing.generator.integration.asr;

/**
 * 流式识别文本增量。
 *
 * @param seq  从 1 递增的序号
 * @param text 增量文本，不是累计文本
 * @param last 是否为最后一块
 */
public record AsrDelta(int seq, String text, boolean last) {
}
