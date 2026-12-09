package com.marketing.generator.service;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.marketing.generator.dto.PromptCreateDTO;
import com.marketing.generator.dto.PromptPageQuery;
import com.marketing.generator.dto.PromptUpdateDTO;
import com.marketing.generator.dto.PromptVO;

public interface PromptService {

    Page<PromptVO> page(PromptPageQuery query);

    Long create(PromptCreateDTO dto);

    void update(Long id, PromptUpdateDTO dto);

    void updateStatus(Long id, Integer enabled);

    /** 更新发布状态: draft 草稿 / published 已发布 / offline 已下线 */
    void updatePublishStatus(Long id, String status);

    void delete(Long id);
}
