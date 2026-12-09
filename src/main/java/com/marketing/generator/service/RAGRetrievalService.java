package com.marketing.generator.service;

import com.marketing.generator.entity.KbSegment;

import java.util.List;

/**
 * RAG 检索服务：问题 → 向量化 → Qdrant 检索 → 返回相关分段。
 */
public interface RAGRetrievalService {

    /**
     * 检索与问题最相关的 Top-K 分段。
     *
     * @param question 用户问题
     * @param userId   用户ID（按用户知识库过滤）
     * @param topK     返回数量
     * @return 命中分段（含相似度分数）
     */
    List<KbSegment> retrieve(String question, Long userId, int topK);
}
