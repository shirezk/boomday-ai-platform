package com.marketing.generator.service;

import com.marketing.generator.entity.KbSegment;

import java.util.List;

public interface KbSegmentService {

    /**
     * 异步分段：按 200-500 字滑窗切分（50 字重叠），创建 KbSegment 记录，
     * 完成后触发索引。
     */
    void segmentDocument(Long docId);

    /**
     * 查询文档下前 limit 段（按 segmentIndex 升序）。
     */
    List<KbSegment> listByDocId(Long docId, int limit);

    /**
     * 删除文档关联的所有分段。
     */
    void deleteByDocId(Long docId);
}
