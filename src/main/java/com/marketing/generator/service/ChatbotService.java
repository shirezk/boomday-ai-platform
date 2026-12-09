package com.marketing.generator.service;

import com.marketing.generator.dto.ChatRequestDTO;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

public interface ChatbotService {

    /**
     * SSE 流式对话：检索知识库 → 构造多轮上下文 → LLM 流式生成 → 推送增量。
     */
    SseEmitter chat(ChatRequestDTO dto, Long userId);

    /**
     * SSE 流式对话（带任务ID）：检索知识库 → 构造多轮上下文 → LLM 流式生成 → 推送增量。
     */
    SseEmitter chat(ChatRequestDTO dto, Long userId, Long taskId);
}
