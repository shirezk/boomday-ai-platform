package com.marketing.generator.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.marketing.generator.common.BusinessException;
import com.marketing.generator.dto.PromptCreateDTO;
import com.marketing.generator.dto.PromptPageQuery;
import com.marketing.generator.dto.PromptUpdateDTO;
import com.marketing.generator.dto.PromptVO;
import com.marketing.generator.entity.SysPrompt;
import com.marketing.generator.entity.SysPromptVersion;
import com.marketing.generator.mapper.SysPromptMapper;
import com.marketing.generator.mapper.SysPromptVersionMapper;
import com.marketing.generator.service.PromptService;
import com.marketing.generator.service.PromptTemplateService;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.time.LocalDateTime;
import java.util.stream.Collectors;

@Service
public class PromptServiceImpl implements PromptService {

    private static final String STATUS_DRAFT = "draft";
    private static final String STATUS_PUBLISHED = "published";
    private static final String STATUS_OFFLINE = "offline";

    private final SysPromptMapper sysPromptMapper;
    private final SysPromptVersionMapper sysPromptVersionMapper;
    private final PromptTemplateService promptTemplateService;

    public PromptServiceImpl(SysPromptMapper sysPromptMapper,
                             SysPromptVersionMapper sysPromptVersionMapper,
                             PromptTemplateService promptTemplateService) {
        this.sysPromptMapper = sysPromptMapper;
        this.sysPromptVersionMapper = sysPromptVersionMapper;
        this.promptTemplateService = promptTemplateService;
    }

    @Override
    public Page<PromptVO> page(PromptPageQuery query) {
        long current = query.getCurrent() == null ? 1L : query.getCurrent();
        long size = query.getSize() == null ? 10L : query.getSize();
        Page<SysPrompt> promptPage = new Page<>(current, size);
        LambdaQueryWrapper<SysPrompt> wrapper = new LambdaQueryWrapper<>();
        if (StringUtils.hasText(query.getModule())) {
            wrapper.eq(SysPrompt::getModule, query.getModule());
        }
        if (StringUtils.hasText(query.getPlatform())) {
            wrapper.eq(SysPrompt::getPlatform, query.getPlatform());
        }
        if (StringUtils.hasText(query.getChannel())) {
            wrapper.eq(SysPrompt::getChannel, query.getChannel());
        }
        if (StringUtils.hasText(query.getPromptType())) {
            wrapper.eq(SysPrompt::getPromptType, query.getPromptType());
        }
        if (StringUtils.hasText(query.getCode())) {
            wrapper.eq(SysPrompt::getCode, query.getCode());
        }
        if (StringUtils.hasText(query.getPromptStatus())) {
            wrapper.eq(SysPrompt::getPromptStatus, query.getPromptStatus());
        }
        wrapper.orderByDesc(SysPrompt::getId);
        sysPromptMapper.selectPage(promptPage, wrapper);
        Page<PromptVO> result = new Page<>(promptPage.getCurrent(), promptPage.getSize(), promptPage.getTotal());
        result.setRecords(promptPage.getRecords().stream()
                .map(this::toVO)
                .collect(Collectors.toList()));
        return result;
    }

    @Override
    public Long create(PromptCreateDTO dto) {
        if (existsByCode(dto.getCode(), null)) {
            throw new BusinessException(400, "提示词编码已存在: " + dto.getCode());
        }
        SysPrompt prompt = new SysPrompt();
        prompt.setCode(dto.getCode());
        prompt.setName(dto.getName());
        prompt.setPlatform(dto.getPlatform());
        prompt.setChannel(dto.getChannel());
        prompt.setModule(StringUtils.hasText(dto.getModule()) ? dto.getModule() : "marketing");
        // 新建默认草稿，需显式发布后才参与运行时拼装，避免“启用即上线”
        prompt.setPromptStatus(normalizeStatus(dto.getPromptStatus(), STATUS_DRAFT));
        prompt.setPromptType(dto.getPromptType());
        prompt.setModel(dto.getModel());
        prompt.setContent(dto.getContent());
        prompt.setEnabled(dto.getEnabled() == null ? 1 : dto.getEnabled());
        prompt.setRemark(dto.getRemark());
        sysPromptMapper.insert(prompt);
        promptTemplateService.evictAll();
        return prompt.getId();
    }

    @Override
    public void update(Long id, PromptUpdateDTO dto) {
        SysPrompt prompt = requireExists(id);
        if (StringUtils.hasText(dto.getCode())) {
            if (existsByCode(dto.getCode(), id)) {
                throw new BusinessException(400, "提示词编码已存在: " + dto.getCode());
            }
            prompt.setCode(dto.getCode());
        }
        if (StringUtils.hasText(dto.getName())) {
            prompt.setName(dto.getName());
        }
        if (StringUtils.hasText(dto.getPlatform())) {
            prompt.setPlatform(dto.getPlatform());
        }
        if (dto.getChannel() != null) {
            // 允许清空频道（传空字符串即取消关联）
            prompt.setChannel(dto.getChannel().isBlank() ? null : dto.getChannel());
        }
        if (StringUtils.hasText(dto.getModule())) {
            prompt.setModule(dto.getModule());
        }
        if (StringUtils.hasText(dto.getPromptStatus())) {
            prompt.setPromptStatus(normalizeStatus(dto.getPromptStatus(), STATUS_DRAFT));
        }
        if (StringUtils.hasText(dto.getPromptType())) {
            prompt.setPromptType(dto.getPromptType());
        }
        if (StringUtils.hasText(dto.getModel())) {
            prompt.setModel(dto.getModel());
        }
        if (StringUtils.hasText(dto.getContent())) {
            String oldContent = prompt.getContent();
            if (oldContent != null && !oldContent.equals(dto.getContent())) {
                saveVersion(id, oldContent, dto.getChangeSummary(), dto.getOperator());
            }
            prompt.setContent(dto.getContent());
        }
        if (dto.getEnabled() != null) {
            prompt.setEnabled(dto.getEnabled());
        }
        if (dto.getRemark() != null) {
            prompt.setRemark(dto.getRemark());
        }
        sysPromptMapper.updateById(prompt);
        promptTemplateService.evictAll();
    }

    private void saveVersion(Long promptId, String content, String changeSummary, String operator) {
        Integer maxNo = sysPromptVersionMapper.selectList(
                new LambdaQueryWrapper<SysPromptVersion>()
                        .eq(SysPromptVersion::getPromptId, promptId)
                        .orderByDesc(SysPromptVersion::getVersionNo).last("LIMIT 1"))
                .stream().findFirst().map(SysPromptVersion::getVersionNo).orElse(0);
        SysPromptVersion version = new SysPromptVersion();
        version.setPromptId(promptId);
        version.setContent(content);
        version.setChangeSummary(changeSummary != null ? changeSummary : "编辑保存");
        version.setOperator(operator != null ? operator : "admin");
        version.setVersionNo(maxNo + 1);
        version.setCreateTime(LocalDateTime.now());
        sysPromptVersionMapper.insert(version);
    }

    @Override
    public void updateStatus(Long id, Integer enabled) {
        SysPrompt prompt = requireExists(id);
        prompt.setEnabled(enabled);
        sysPromptMapper.updateById(prompt);
        promptTemplateService.evictAll();
    }

    @Override
    public void updatePublishStatus(Long id, String status) {
        SysPrompt prompt = requireExists(id);
        prompt.setPromptStatus(normalizeStatus(status, STATUS_DRAFT));
        sysPromptMapper.updateById(prompt);
        promptTemplateService.evictAll();
    }

    /**
     * 校验发布状态，非法值直接拒绝；为空时使用 fallback。
     */
    private String normalizeStatus(String status, String fallback) {
        if (!StringUtils.hasText(status)) {
            return fallback;
        }
        String normalized = status.trim().toLowerCase();
        if (!STATUS_DRAFT.equals(normalized)
                && !STATUS_PUBLISHED.equals(normalized)
                && !STATUS_OFFLINE.equals(normalized)) {
            throw new BusinessException(400, "无效的发布状态: " + status);
        }
        return normalized;
    }

    @Override
    public void delete(Long id) {
        requireExists(id);
        sysPromptMapper.deleteById(id);
        promptTemplateService.evictAll();
    }

    private SysPrompt requireExists(Long id) {
        SysPrompt prompt = sysPromptMapper.selectById(id);
        if (prompt == null) {
            throw new BusinessException(404, "提示词不存在");
        }
        return prompt;
    }

    private boolean existsByCode(String code, Long excludeId) {
        LambdaQueryWrapper<SysPrompt> wrapper = new LambdaQueryWrapper<SysPrompt>()
                .eq(SysPrompt::getCode, code);
        if (excludeId != null) {
            wrapper.ne(SysPrompt::getId, excludeId);
        }
        Long count = sysPromptMapper.selectCount(wrapper);
        return count != null && count > 0;
    }

    private PromptVO toVO(SysPrompt entity) {
        return PromptVO.from(entity);
    }
}
