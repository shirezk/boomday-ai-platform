package com.marketing.generator.integration.llm;

/**
 * LLM 调用结果（含 token 用量），供网关回写 llm_call_log 与成本计量。
 */
public record LlmResult(String content, int promptTokens, int completionTokens, int totalTokens) {

    public static LlmResult ofContent(String content) {
        return new LlmResult(content, 0, 0, 0);
    }

    public static LlmResult empty() {
        return new LlmResult(null, 0, 0, 0);
    }
}
