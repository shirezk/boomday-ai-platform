package com.marketing.generator.service;

import com.marketing.generator.entity.KbSegment;

import java.util.List;

/**
 * 向量存取服务，封装 Qdrant 向量数据库操作。
 */
public interface VectorStoreService {

    /**
     * 确保 collection 存在（不存在则按指定维度+余弦距离创建）。
     */
    void ensureCollection(int dimension);

    /**
     * 批量写入/更新向量点。
     *
     * @param segments 分段实体列表（payload 取 docId/userId/docTitle 等）
     * @param vectors  与 segments 一一对应的向量
     * @param userId   文档所属用户ID（用于检索时按用户过滤）
     * @param docTitle 文档标题（存入 payload 便于检索展示）
     */
    void upsertPoints(List<KbSegment> segments, List<float[]> vectors, Long userId, String docTitle);

    /**
     * 向量相似度检索。
     *
     * @param queryVector 查询向量
     * @param topK        返回数量
     * @param userId      可选：按用户过滤（null 表示不过滤）
     * @return 命中的分段（含相似度分数）
     */
    List<KbSegment> search(float[] queryVector, int topK, Long userId);

    /**
     * 按文档 ID 删除该文档的所有向量点。
     */
    void deleteByDocumentId(Long docId);
}
