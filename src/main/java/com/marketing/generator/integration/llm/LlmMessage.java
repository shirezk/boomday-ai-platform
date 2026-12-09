package com.marketing.generator.integration.llm;

/**
 * 一条对话消息（用于消息模式的流式调用，保留多轮上下文）。
 */
public record LlmMessage(String role, String content) {
}
