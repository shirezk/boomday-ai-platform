package com.marketing.generator.service;

/**
 * Embedding 索引服务：对文档分段生成向量并写入 Qdrant。
 */
public interface KbIndexService {

    /**
     * 异步索引文档：取分段 → 生成 embedding → 写入 kb_segments.vector_embedding + Qdrant。
     * 成功 indexStatus=3，失败 indexStatus=4。
     */
    void indexDocument(Long docId);
}
