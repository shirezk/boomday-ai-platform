package com.marketing.generator.service;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.marketing.generator.dto.MailConfigCreateDTO;
import com.marketing.generator.dto.MailConfigPageQuery;
import com.marketing.generator.dto.MailConfigUpdateDTO;
import com.marketing.generator.dto.MailConfigVO;
import com.marketing.generator.entity.SysMailConfig;

public interface MailConfigService {

    Page<MailConfigVO> page(MailConfigPageQuery query);

    Long create(MailConfigCreateDTO dto);

    void update(Long id, MailConfigUpdateDTO dto);

    void updateStatus(Long id, Integer enabled);

    void delete(Long id);

    SysMailConfig getEnabledConfig();

    void testSend(Long id, String to);
}
