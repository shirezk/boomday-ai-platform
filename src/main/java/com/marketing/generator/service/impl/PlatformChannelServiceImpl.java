package com.marketing.generator.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.marketing.generator.common.BusinessException;
import com.marketing.generator.entity.SysPlatformChannel;
import com.marketing.generator.entity.SysPrompt;
import com.marketing.generator.mapper.SysPlatformChannelMapper;
import com.marketing.generator.mapper.SysPromptMapper;
import com.marketing.generator.service.PlatformChannelService;
import com.marketing.generator.service.PromptTemplateService;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.util.List;

@Service
public class PlatformChannelServiceImpl implements PlatformChannelService {

    private final SysPlatformChannelMapper sysPlatformChannelMapper;
    private final SysPromptMapper sysPromptMapper;
    private final PromptTemplateService promptTemplateService;

    public PlatformChannelServiceImpl(SysPlatformChannelMapper sysPlatformChannelMapper,
                                      SysPromptMapper sysPromptMapper,
                                      PromptTemplateService promptTemplateService) {
        this.sysPlatformChannelMapper = sysPlatformChannelMapper;
        this.sysPromptMapper = sysPromptMapper;
        this.promptTemplateService = promptTemplateService;
    }

    @Override
    public Page<SysPlatformChannel> page(String platform, int current, int size) {
        Page<SysPlatformChannel> page = new Page<>(current, size);
        LambdaQueryWrapper<SysPlatformChannel> wrapper = new LambdaQueryWrapper<>();
        if (StringUtils.hasText(platform)) {
            wrapper.eq(SysPlatformChannel::getPlatform, platform);
        }
        wrapper.orderByAsc(SysPlatformChannel::getSortOrder)
                .orderByDesc(SysPlatformChannel::getId);
        return sysPlatformChannelMapper.selectPage(page, wrapper);
    }

    @Override
    public List<SysPlatformChannel> listAll(String platform) {
        LambdaQueryWrapper<SysPlatformChannel> wrapper = new LambdaQueryWrapper<>();
        if (StringUtils.hasText(platform)) {
            wrapper.eq(SysPlatformChannel::getPlatform, platform);
        }
        wrapper.orderByAsc(SysPlatformChannel::getSortOrder)
                .orderByDesc(SysPlatformChannel::getId);
        return sysPlatformChannelMapper.selectList(wrapper);
    }

    @Override
    public List<SysPlatformChannel> listEnabledByPlatform(String platform) {
        LambdaQueryWrapper<SysPlatformChannel> wrapper = new LambdaQueryWrapper<SysPlatformChannel>()
                .eq(SysPlatformChannel::getPlatform, platform)
                .eq(SysPlatformChannel::getEnabled, 1)
                .orderByAsc(SysPlatformChannel::getSortOrder);
        return sysPlatformChannelMapper.selectList(wrapper);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public SysPlatformChannel create(SysPlatformChannel channel) {
        if (!StringUtils.hasText(channel.getPlatform()) || !StringUtils.hasText(channel.getChannel())) {
            throw new BusinessException(400, "平台和频道标识不能为空");
        }
        try {
            sysPlatformChannelMapper.insert(channel);
        } catch (DuplicateKeyException e) {
            throw new BusinessException(400, "频道已存在: " + channel.getPlatform() + "/" + channel.getChannel());
        }
        createPromptTemplate(channel, "fallback", channel.getChannelName() + "保底提示词");
        createPromptTemplate(channel, "skill", channel.getChannelName() + "技能提示词");
        promptTemplateService.evictAll();
        return channel;
    }

    private void createPromptTemplate(SysPlatformChannel channel, String promptType, String name) {
        SysPrompt prompt = new SysPrompt();
        prompt.setCode(channel.getChannel() + "_" + promptType);
        prompt.setName(name);
        prompt.setPlatform(channel.getPlatform());
        prompt.setChannel(channel.getChannel());
        prompt.setPromptType(promptType);
        prompt.setModule("marketing");
        prompt.setContent("请编辑频道提示词内容");
        prompt.setEnabled(0);
        prompt.setPromptStatus("draft");
        sysPromptMapper.insert(prompt);
    }

    @Override
    public void update(SysPlatformChannel channel) {
        requireExists(channel.getId());
        try {
            sysPlatformChannelMapper.updateById(channel);
        } catch (DuplicateKeyException e) {
            throw new BusinessException(400, "频道已存在: " + channel.getPlatform() + "/" + channel.getChannel());
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void delete(Long id) {
        SysPlatformChannel channel = requireExists(id);
        // 仅清理当前平台下的同频道提示词，避免误删其他平台的同名频道
        sysPromptMapper.delete(new LambdaQueryWrapper<SysPrompt>()
                .eq(SysPrompt::getPlatform, channel.getPlatform())
                .eq(SysPrompt::getChannel, channel.getChannel()));
        sysPlatformChannelMapper.deleteById(id);
        promptTemplateService.evictAll();
    }

    @Override
    public void toggleStatus(Long id, Integer enabled) {
        SysPlatformChannel channel = requireExists(id);
        channel.setEnabled(enabled);
        sysPlatformChannelMapper.updateById(channel);
    }

    private SysPlatformChannel requireExists(Long id) {
        SysPlatformChannel channel = sysPlatformChannelMapper.selectById(id);
        if (channel == null) {
            throw new BusinessException(404, "频道不存在");
        }
        return channel;
    }
}
