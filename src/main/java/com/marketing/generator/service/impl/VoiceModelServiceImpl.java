package com.marketing.generator.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.marketing.generator.common.BusinessException;
import com.marketing.generator.dto.VoiceModelCreateDTO;
import com.marketing.generator.dto.VoiceModelUpdateDTO;
import com.marketing.generator.entity.VoiceModel;
import com.marketing.generator.mapper.VoiceModelMapper;
import com.marketing.generator.service.VoiceModelService;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.util.List;

@Service
public class VoiceModelServiceImpl implements VoiceModelService {

    private final VoiceModelMapper voiceModelMapper;

    public VoiceModelServiceImpl(VoiceModelMapper voiceModelMapper) {
        this.voiceModelMapper = voiceModelMapper;
    }

    @Override
    public List<VoiceModel> listEnabled(String gender) {
        LambdaQueryWrapper<VoiceModel> wrapper = new LambdaQueryWrapper<VoiceModel>()
                .eq(VoiceModel::getEnabled, 1)
                .orderByAsc(VoiceModel::getSortOrder)
                .orderByDesc(VoiceModel::getId);
        if (StringUtils.hasText(gender)) {
            wrapper.eq(VoiceModel::getGender, gender);
        }
        return voiceModelMapper.selectList(wrapper);
    }

    @Override
    public List<VoiceModel> listAll() {
        return voiceModelMapper.selectList(
                new LambdaQueryWrapper<VoiceModel>()
                        .orderByAsc(VoiceModel::getSortOrder)
                        .orderByDesc(VoiceModel::getId));
    }

    @Override
    public Long create(VoiceModelCreateDTO dto) {
        VoiceModel model = new VoiceModel();
        model.setName(dto.getName());
        model.setProvider(dto.getProvider() == null ? "mimo" : dto.getProvider());
        model.setVoiceId(dto.getVoiceId());
        model.setModelType(dto.getModelType() == null ? "preset" : dto.getModelType());
        model.setGender(dto.getGender() == null ? "neutral" : dto.getGender());
        model.setLanguage(dto.getLanguage() == null ? "zh" : dto.getLanguage());
        model.setDescription(dto.getDescription());
        model.setSampleAudioUrl(dto.getSampleAudioUrl());
        model.setIsRecommended(dto.getIsRecommended() == null ? 0 : dto.getIsRecommended());
        model.setSortOrder(dto.getSortOrder() == null ? 0 : dto.getSortOrder());
        model.setEnabled(dto.getEnabled() == null ? 1 : dto.getEnabled());
        voiceModelMapper.insert(model);
        return model.getId();
    }

    @Override
    public void update(Long id, VoiceModelUpdateDTO dto) {
        VoiceModel model = requireModel(id);
        if (StringUtils.hasText(dto.getName())) {
            model.setName(dto.getName());
        }
        if (StringUtils.hasText(dto.getProvider())) {
            model.setProvider(dto.getProvider());
        }
        if (StringUtils.hasText(dto.getVoiceId())) {
            model.setVoiceId(dto.getVoiceId());
        }
        if (StringUtils.hasText(dto.getModelType())) {
            model.setModelType(dto.getModelType());
        }
        if (StringUtils.hasText(dto.getGender())) {
            model.setGender(dto.getGender());
        }
        if (StringUtils.hasText(dto.getLanguage())) {
            model.setLanguage(dto.getLanguage());
        }
        if (dto.getDescription() != null) {
            model.setDescription(dto.getDescription());
        }
        if (dto.getSampleAudioUrl() != null) {
            model.setSampleAudioUrl(dto.getSampleAudioUrl());
        }
        if (dto.getIsRecommended() != null) {
            model.setIsRecommended(dto.getIsRecommended());
        }
        if (dto.getSortOrder() != null) {
            model.setSortOrder(dto.getSortOrder());
        }
        if (dto.getEnabled() != null) {
            model.setEnabled(dto.getEnabled());
        }
        voiceModelMapper.updateById(model);
    }

    @Override
    public void delete(Long id) {
        requireModel(id);
        voiceModelMapper.deleteById(id);
    }

    @Override
    public void toggleRecommend(Long id) {
        VoiceModel model = requireModel(id);
        int current = model.getIsRecommended() == null ? 0 : model.getIsRecommended();
        model.setIsRecommended(current == 1 ? 0 : 1);
        voiceModelMapper.updateById(model);
    }

    private VoiceModel requireModel(Long id) {
        VoiceModel model = voiceModelMapper.selectById(id);
        if (model == null) {
            throw new BusinessException(404, "音色不存在");
        }
        return model;
    }
}
