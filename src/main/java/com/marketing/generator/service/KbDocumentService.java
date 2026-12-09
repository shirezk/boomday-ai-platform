package com.marketing.generator.service;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.marketing.generator.entity.KbDocument;
import com.marketing.generator.entity.KbSegment;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;

public interface KbDocumentService {

    /**
     * 上传文档：保存文件 + 创建 KbDocument 记录（indexStatus=1待处理）。
     */
    KbDocument uploadDocument(MultipartFile file, Long userId);

    /**
     * 异步解析文档（提取纯文本），完成后触发分段。
     */
    void parseDocument(Long docId);

    /**
     * 文档详情（校验用户归属）。
     */
    KbDocument getDocument(Long id, Long userId);

    /**
     * 分页查询当前用户文档列表，支持按标题模糊搜索。
     */
    Page<KbDocument> pageDocuments(Long userId, long current, long size, Integer indexStatus, String title);

    /**
     * 当前用户各索引状态文档数量统计（服务端全量口径）。
     */
    java.util.Map<String, Long> countByStatus(Long userId);

    /**
     * 文档前 N 段预览。
     */
    List<KbSegment> previewSegments(Long docId, int limit);

    /**
     * 删除文档 + 关联分段 + Qdrant 向量。
     */
    void deleteDocument(Long id, Long userId);

    /**
     * 重新索引：清空原向量 → 重新分段 → 重新索引。
     */
    void reindexDocument(Long id, Long userId);
}
