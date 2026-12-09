package com.marketing.generator.service;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.marketing.generator.dto.AuditRecordPageQuery;
import com.marketing.generator.dto.AuditRecordVO;

public interface AuditService {

    /**
     * 文本审核: 调用 LLM 多维度审核,根据规则阈值判定状态并保存记录
     */
    AuditRecordVO auditText(String text, Long userId);

    /**
     * 图像审核: OCR 提取文本 + LLM 多维度审核,根据规则阈值判定状态并保存记录
     */
    AuditRecordVO auditImage(String imageUrl, Long userId);

    /**
     * 当前用户的审核记录分页列表
     */
    Page<AuditRecordVO> getUserRecords(Long userId, AuditRecordPageQuery query);

    /**
     * 记录详情
     */
    AuditRecordVO getRecord(Long id);

    /**
     * 按记录 ID + 所属用户查询详情，避免越权读取他人记录
     */
    AuditRecordVO getRecord(Long id, Long userId);

    /**
     * 管理端复核队列分页(可按 status 筛选)
     */
    Page<AuditRecordVO> getReviewQueue(AuditRecordPageQuery query);

    /**
     * 人工复核操作: 通过 / 违规 / 误报
     */
    void review(Long id, String result, String remark, Long reviewerId);

    /**
     * 批量复核
     */
    void batchReview(java.util.List<Long> ids, String result, String remark, Long reviewerId);
}
