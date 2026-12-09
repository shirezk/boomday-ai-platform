package com.marketing.generator.service;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.marketing.generator.dto.LlmModelCreateDTO;
import com.marketing.generator.dto.LlmModelPageQuery;
import com.marketing.generator.dto.LlmModelUpdateDTO;
import com.marketing.generator.dto.LlmModelVO;
import com.marketing.generator.entity.SysLlmModel;

import java.util.List;

public interface LlmModelService {

    Page<LlmModelVO> page(LlmModelPageQuery query);

    Long create(LlmModelCreateDTO dto);

    void update(Long id, LlmModelUpdateDTO dto);

    void updateStatus(Long id, Integer enabled);

    void delete(Long id);

    SysLlmModel getEnabledByCode(String code);

    SysLlmModel getEnabledByModelName(String modelName);

    List<SysLlmModel> getEnabledByType(String modelType);

    void testModelConnectivity(String code);
}
