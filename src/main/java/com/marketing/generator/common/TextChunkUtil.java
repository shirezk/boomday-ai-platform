package com.marketing.generator.common;

import java.util.ArrayList;
import java.util.List;

/**
 * 文本分片工具：长文本的 LLM 分段处理，避免单次请求耗时过长被网关读超时断开（504）。
 */
public final class TextChunkUtil {

    private TextChunkUtil() {
    }

    /**
     * 按段落切分文本，单片不超过指定字符数；超长单行按长度硬切。
     */
    public static List<String> split(String content, int chunkSize) {
        if (content == null || content.isEmpty()) {
            return List.of();
        }
        List<String> chunks = new ArrayList<>();
        StringBuilder current = new StringBuilder();
        for (String paragraph : content.split("\n")) {
            if (paragraph.length() > chunkSize) {
                if (current.length() > 0) {
                    chunks.add(current.toString());
                    current.setLength(0);
                }
                for (int i = 0; i < paragraph.length(); i += chunkSize) {
                    chunks.add(paragraph.substring(i, Math.min(paragraph.length(), i + chunkSize)));
                }
                continue;
            }
            if (current.length() + paragraph.length() + 1 > chunkSize && current.length() > 0) {
                chunks.add(current.toString());
                current.setLength(0);
            }
            current.append(paragraph).append('\n');
        }
        if (current.length() > 0) {
            chunks.add(current.toString());
        }
        return chunks;
    }
}
