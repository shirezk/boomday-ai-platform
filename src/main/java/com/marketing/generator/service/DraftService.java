package com.marketing.generator.service;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.marketing.generator.dto.draft.DraftVO;
import com.marketing.generator.dto.draft.SaveDraftDTO;

import java.util.List;

/**
 * 内容草稿服务。
 * 所有方法均校验用户权限，确保只能操作自己的草稿。
 */
public interface DraftService {

    /**
     * 草稿列表（按 keyword 模糊匹配 title）。
     */
    Page<DraftVO> listDrafts(Long userId, String keyword, int page, int size);

    /**
     * 草稿详情（校验权限）。
     */
    DraftVO getDraft(Long id, Long userId);

    /**
     * 保存草稿（id 为空则新建，非空则更新）。
     *
     * @return 草稿ID
     */
    Long saveDraft(SaveDraftDTO dto, Long userId);

    /**
     * 删除草稿（校验权限）。
     */
    void deleteDraft(Long id, Long userId);

    /**
     * 批量删除草稿（仅删除属于当前用户的）。
     */
    void batchDelete(List<Long> ids, Long userId);

    /**
     * 自动保存（内部调用，30秒间隔由前端控制）。
     */
    void autoSave(Long userId, String content, String platform, String title);
}
