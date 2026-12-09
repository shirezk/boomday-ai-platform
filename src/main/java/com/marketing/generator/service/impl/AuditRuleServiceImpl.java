package com.marketing.generator.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.marketing.generator.common.BusinessException;
import com.marketing.generator.dto.AuditRuleUpdateDTO;
import com.marketing.generator.entity.AuditRule;
import com.marketing.generator.mapper.AuditRuleMapper;
import com.marketing.generator.service.AuditRuleService;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.util.List;

/**
 * 审核规则配置服务:
 *  - 规则变更实时生效(每次查询直读 DB,不缓存)
 *  - 规则用于 AuditServiceImpl#decideStatus 中阈值判定
 */
@Service
public class AuditRuleServiceImpl implements AuditRuleService {

    private final AuditRuleMapper auditRuleMapper;

    public AuditRuleServiceImpl(AuditRuleMapper auditRuleMapper) {
        this.auditRuleMapper = auditRuleMapper;
    }

    @Override
    public List<AuditRule> getRules(String auditType) {
        LambdaQueryWrapper<AuditRule> wrapper = new LambdaQueryWrapper<AuditRule>()
                .orderByAsc(AuditRule::getAuditType)
                .orderByAsc(AuditRule::getDimension);
        if (StringUtils.hasText(auditType)) {
            wrapper.eq(AuditRule::getAuditType, auditType);
        }
        return auditRuleMapper.selectList(wrapper);
    }

    @Override
    public void updateRule(Long id, AuditRuleUpdateDTO dto) {
        AuditRule rule = auditRuleMapper.selectById(id);
        if (rule == null) {
            throw new BusinessException(404, "审核规则不存在");
        }
        if (StringUtils.hasText(dto.getName())) {
            rule.setName(dto.getName());
        }
        if (dto.getThresholdPass() != null) {
            rule.setThresholdPass(dto.getThresholdPass());
        }
        if (dto.getThresholdSuspicious() != null) {
            rule.setThresholdSuspicious(dto.getThresholdSuspicious());
        }
        if (dto.getThresholdViolation() != null) {
            rule.setThresholdViolation(dto.getThresholdViolation());
        }
        if (StringUtils.hasText(dto.getAction())) {
            if (!"auto_pass".equals(dto.getAction())
                    && !"auto_violate".equals(dto.getAction())
                    && !"manual_review".equals(dto.getAction())) {
                throw new BusinessException(400, "无效的处置策略: " + dto.getAction());
            }
            rule.setAction(dto.getAction());
        }
        if (dto.getEnabled() != null) {
            rule.setEnabled(dto.getEnabled());
        }
        rule.setUpdateTime(java.time.LocalDateTime.now());
        auditRuleMapper.updateById(rule);
        // 规则变更实时生效: 查询时不使用缓存,所以无需清理
    }

    @Override
    public AuditRule createRule(AuditRuleUpdateDTO dto) {
        if (!StringUtils.hasText(dto.getName())) {
            throw new BusinessException(400, "规则名称不能为空");
        }
        if (!StringUtils.hasText(dto.getAuditType())) {
            throw new BusinessException(400, "审核类型不能为空");
        }
        if (!"text".equals(dto.getAuditType()) && !"image".equals(dto.getAuditType())) {
            throw new BusinessException(400, "审核类型仅支持 text/image");
        }
        if (!StringUtils.hasText(dto.getDimension())) {
            throw new BusinessException(400, "审核维度不能为空");
        }
        String action = StringUtils.hasText(dto.getAction()) ? dto.getAction() : "manual_review";
        if (!"auto_pass".equals(action) && !"auto_violate".equals(action) && !"manual_review".equals(action)) {
            throw new BusinessException(400, "无效的处置策略: " + action);
        }
        AuditRule rule = new AuditRule();
        rule.setName(dto.getName().trim());
        rule.setAuditType(dto.getAuditType());
        rule.setDimension(dto.getDimension());
        rule.setThresholdPass(dto.getThresholdPass() != null
                ? dto.getThresholdPass() : java.math.BigDecimal.valueOf(30));
        rule.setThresholdSuspicious(dto.getThresholdSuspicious() != null
                ? dto.getThresholdSuspicious() : java.math.BigDecimal.valueOf(60));
        rule.setThresholdViolation(dto.getThresholdViolation() != null
                ? dto.getThresholdViolation() : java.math.BigDecimal.valueOf(80));
        rule.setAction(action);
        rule.setEnabled(dto.getEnabled() != null ? dto.getEnabled() : 1);
        rule.setCreateTime(java.time.LocalDateTime.now());
        rule.setUpdateTime(java.time.LocalDateTime.now());
        auditRuleMapper.insert(rule);
        return rule;
    }

    @Override
    public void toggleRule(Long id, Integer enabled) {
        AuditRule rule = auditRuleMapper.selectById(id);
        if (rule == null) {
            throw new BusinessException(404, "审核规则不存在");
        }
        if (enabled == null || (enabled != 0 && enabled != 1)) {
            throw new BusinessException(400, "启用状态仅支持 0/1");
        }
        rule.setEnabled(enabled);
        rule.setUpdateTime(java.time.LocalDateTime.now());
        auditRuleMapper.updateById(rule);
    }

    @Override
    public void deleteRule(Long id) {
        AuditRule rule = auditRuleMapper.selectById(id);
        if (rule == null) {
            throw new BusinessException(404, "审核规则不存在");
        }
        auditRuleMapper.deleteById(id);
    }
}
