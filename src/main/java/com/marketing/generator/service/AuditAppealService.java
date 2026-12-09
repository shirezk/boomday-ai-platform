package com.marketing.generator.service;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.marketing.generator.dto.AuditAppealPageQuery;
import com.marketing.generator.dto.AuditAppealSubmitRequest;
import com.marketing.generator.dto.AuditAppealVO;
import com.marketing.generator.entity.AuditAppeal;

public interface AuditAppealService {

    AuditAppeal submit(Long userId, AuditAppealSubmitRequest request);

    Page<AuditAppeal> pageMy(AuditAppealPageQuery query, Long userId);

    Page<AuditAppealVO> adminPage(AuditAppealPageQuery query);

    void handle(Long id, boolean approve, String note, Long adminId);
}
