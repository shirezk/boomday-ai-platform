package com.marketing.generator.service;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.marketing.generator.dto.CaseImportDTO;
import com.marketing.generator.dto.CaseVO;
import com.marketing.generator.entity.CaseLibrary;

import java.util.List;

public interface CaseService {

    Long importCase(CaseImportDTO dto);

    List<CaseLibrary> search(String platform, String hotTopic, int topK);

    Page<CaseVO> page(long current, long size, String platform);

    void delete(Long id);
}
