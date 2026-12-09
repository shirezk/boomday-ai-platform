package com.marketing.generator.service;

import com.marketing.generator.dto.AuditRuleUpdateDTO;
import com.marketing.generator.entity.AuditRule;

import java.util.List;

public interface AuditRuleService {

    /**
     * 按审核类型获取规则列表
     */
    List<AuditRule> getRules(String auditType);

    /**
     * 更新规则(阈值/处置策略/启用状态)
     */
    void updateRule(Long id, AuditRuleUpdateDTO dto);

    /**
     * 新增规则
     */
    AuditRule createRule(AuditRuleUpdateDTO dto);

    /**
     * 启用/禁用规则
     */
    void toggleRule(Long id, Integer enabled);

    /**
     * 删除规则
     */
    void deleteRule(Long id);
}
