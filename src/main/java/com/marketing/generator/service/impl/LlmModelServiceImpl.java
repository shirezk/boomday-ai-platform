package com.marketing.generator.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.marketing.generator.common.BusinessException;
import com.marketing.generator.dto.LlmModelCreateDTO;
import com.marketing.generator.dto.LlmModelPageQuery;
import com.marketing.generator.dto.LlmModelUpdateDTO;
import com.marketing.generator.dto.LlmModelVO;
import com.marketing.generator.entity.SysLlmModel;
import com.marketing.generator.mapper.SysLlmModelMapper;
import com.marketing.generator.service.LlmModelService;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.util.List;

import java.util.stream.Collectors;

@Service
public class LlmModelServiceImpl implements LlmModelService {

    private final SysLlmModelMapper sysLlmModelMapper;
    private final com.marketing.generator.service.LlmDispatchService llmDispatchService;

    public LlmModelServiceImpl(SysLlmModelMapper sysLlmModelMapper,
                               com.marketing.generator.service.LlmDispatchService llmDispatchService) {
        this.sysLlmModelMapper = sysLlmModelMapper;
        this.llmDispatchService = llmDispatchService;
    }

    @Override
    public Page<LlmModelVO> page(LlmModelPageQuery query) {
        long current = query.getCurrent() == null ? 1L : query.getCurrent();
        long size = query.getSize() == null ? 10L : query.getSize();
        Page<SysLlmModel> modelPage = new Page<>(current, size);
        LambdaQueryWrapper<SysLlmModel> wrapper = new LambdaQueryWrapper<>();
        if (StringUtils.hasText(query.getProvider())) {
            wrapper.eq(SysLlmModel::getProvider, query.getProvider());
        }
        if (query.getEnabled() != null) {
            wrapper.eq(SysLlmModel::getEnabled, query.getEnabled());
        }
        if (StringUtils.hasText(query.getModelType())) {
            wrapper.eq(SysLlmModel::getModelType, query.getModelType());
        }
        wrapper.orderByAsc(SysLlmModel::getSortOrder)
                .orderByDesc(SysLlmModel::getId);
        sysLlmModelMapper.selectPage(modelPage, wrapper);
        Page<LlmModelVO> result = new Page<>(modelPage.getCurrent(), modelPage.getSize(), modelPage.getTotal());
        result.setRecords(modelPage.getRecords().stream()
                .map(LlmModelVO::from)
                .collect(Collectors.toList()));
        return result;
    }

    @Override
    public Long create(LlmModelCreateDTO dto) {
        Long count = sysLlmModelMapper.selectCount(
                new LambdaQueryWrapper<SysLlmModel>().eq(SysLlmModel::getCode, dto.getCode()));
        if (count != null && count > 0) {
            throw new BusinessException(400, "模型编码已存在: " + dto.getCode());
        }
        SysLlmModel model = new SysLlmModel();
        model.setCode(dto.getCode());
        model.setName(dto.getName());
        model.setProvider(dto.getProvider());
        model.setVendorName(dto.getVendorName());
        model.setModelName(dto.getModelName());
        model.setModelType(dto.getModelType() == null ? "text" : dto.getModelType());
        model.setEndpoint(dto.getEndpoint());
        model.setPointsCost(dto.getPointsCost() == null ? 1 : dto.getPointsCost());
        model.setFallbackModelId(dto.getFallbackModelId());
        model.setPriceConfig(dto.getPriceConfig());
        model.setVideoDuration(dto.getVideoDuration());
        model.setVideoAspectRatio(dto.getVideoAspectRatio());
        model.setVideoQualityDefault(dto.getVideoQualityDefault());
        model.setVideoQualityOptions(dto.getVideoQualityOptions());
        model.setVideoFpsDefault(dto.getVideoFpsDefault());
        model.setVideoFpsOptions(dto.getVideoFpsOptions());
        model.setVideoSizeDefault(dto.getVideoSizeDefault());
        model.setVideoSizeOptions(dto.getVideoSizeOptions());
        model.setVideoAudioDefault(dto.getVideoAudioDefault());
        model.setVideoAudioSupported(dto.getVideoAudioSupported());
        model.setVideoI2vSupported(dto.getVideoI2vSupported() == null ? 1 : dto.getVideoI2vSupported());
        model.setVideoLastFrameSupported(dto.getVideoLastFrameSupported() == null ? 0 : dto.getVideoLastFrameSupported());
        model.setVideoMaxShots(dto.getVideoMaxShots());
        model.setVideoCapabilitiesJson(dto.getVideoCapabilitiesJson());
        model.setPricePerSecond(dto.getPricePerSecond());
        model.setEnabled(dto.getEnabled() == null ? 1 : dto.getEnabled());
        model.setSortOrder(dto.getSortOrder() == null ? 0 : dto.getSortOrder());
        model.setRemark(dto.getRemark());
        sysLlmModelMapper.insert(model);
        return model.getId();
    }

    @Override
    public void update(Long id, LlmModelUpdateDTO dto) {
        SysLlmModel model = requireModel(id);
        if (StringUtils.hasText(dto.getCode())) {
            Long count = sysLlmModelMapper.selectCount(
                    new LambdaQueryWrapper<SysLlmModel>()
                            .eq(SysLlmModel::getCode, dto.getCode())
                            .ne(SysLlmModel::getId, id));
            if (count != null && count > 0) {
                throw new BusinessException(400, "模型编码已存在: " + dto.getCode());
            }
            model.setCode(dto.getCode());
        }
        if (StringUtils.hasText(dto.getName())) {
            model.setName(dto.getName());
        }
        if (StringUtils.hasText(dto.getProvider())) {
            model.setProvider(dto.getProvider());
        }
        if (dto.getVendorName() != null) {
            model.setVendorName(dto.getVendorName());
        }
        if (StringUtils.hasText(dto.getModelName())) {
            model.setModelName(dto.getModelName());
        }
        if (StringUtils.hasText(dto.getModelType())) {
            model.setModelType(dto.getModelType());
        }
        if (StringUtils.hasText(dto.getEndpoint())) {
            model.setEndpoint(dto.getEndpoint());
        }
        if (dto.getPointsCost() != null) {
            model.setPointsCost(dto.getPointsCost());
        }
        if (dto.getFallbackModelId() != null) {
            // 传 0 表示清除降级模型
            model.setFallbackModelId(dto.getFallbackModelId() == 0L ? null : dto.getFallbackModelId());
        }
        if (dto.getPriceConfig() != null) {
            model.setPriceConfig(dto.getPriceConfig().isBlank() ? null : dto.getPriceConfig().trim());
        }
        if (dto.getVideoDuration() != null) {
            model.setVideoDuration(dto.getVideoDuration());
        }
        if (dto.getVideoAspectRatio() != null) {
            model.setVideoAspectRatio(dto.getVideoAspectRatio());
        }
        if (dto.getVideoQualityDefault() != null) {
            model.setVideoQualityDefault(dto.getVideoQualityDefault());
        }
        if (dto.getVideoQualityOptions() != null) {
            model.setVideoQualityOptions(dto.getVideoQualityOptions());
        }
        if (dto.getVideoFpsDefault() != null) {
            model.setVideoFpsDefault(dto.getVideoFpsDefault());
        }
        if (dto.getVideoFpsOptions() != null) {
            model.setVideoFpsOptions(dto.getVideoFpsOptions());
        }
        if (dto.getVideoSizeDefault() != null) {
            model.setVideoSizeDefault(dto.getVideoSizeDefault());
        }
        if (dto.getVideoSizeOptions() != null) {
            model.setVideoSizeOptions(dto.getVideoSizeOptions());
        }
        if (dto.getVideoAudioDefault() != null) {
            model.setVideoAudioDefault(dto.getVideoAudioDefault());
        }
        if (dto.getVideoAudioSupported() != null) {
            model.setVideoAudioSupported(dto.getVideoAudioSupported());
        }
        if (dto.getVideoI2vSupported() != null) {
            model.setVideoI2vSupported(dto.getVideoI2vSupported());
        }
        if (dto.getVideoLastFrameSupported() != null) {
            model.setVideoLastFrameSupported(dto.getVideoLastFrameSupported());
        }
        if (dto.getVideoMaxShots() != null) {
            model.setVideoMaxShots(dto.getVideoMaxShots());
        }
        if (dto.getVideoCapabilitiesJson() != null) {
            model.setVideoCapabilitiesJson(dto.getVideoCapabilitiesJson());
        }
        if (dto.getPricePerSecond() != null) {
            model.setPricePerSecond(dto.getPricePerSecond());
        }
        if (dto.getEnabled() != null) {
            model.setEnabled(dto.getEnabled());
        }
        if (dto.getSortOrder() != null) {
            model.setSortOrder(dto.getSortOrder());
        }
        if (dto.getRemark() != null) {
            model.setRemark(dto.getRemark());
        }
        sysLlmModelMapper.updateById(model);
    }

    @Override
    public void updateStatus(Long id, Integer enabled) {
        SysLlmModel model = requireModel(id);
        model.setEnabled(enabled);
        sysLlmModelMapper.updateById(model);
    }

    @Override
    public void delete(Long id) {
        requireModel(id);
        sysLlmModelMapper.deleteById(id);
    }

    @Override
    public SysLlmModel getEnabledByCode(String code) {
        return sysLlmModelMapper.selectOne(
                new LambdaQueryWrapper<SysLlmModel>()
                        .eq(SysLlmModel::getCode, code)
                        .eq(SysLlmModel::getEnabled, 1));
    }

    @Override
    public SysLlmModel getEnabledByModelName(String modelName) {
        return sysLlmModelMapper.selectOne(
                new LambdaQueryWrapper<SysLlmModel>()
                        .eq(SysLlmModel::getModelName, modelName)
                        .eq(SysLlmModel::getEnabled, 1)
                        .last("LIMIT 1"));
    }

    @Override
    public List<SysLlmModel> getEnabledByType(String modelType) {
        return sysLlmModelMapper.selectList(
                new LambdaQueryWrapper<SysLlmModel>()
                        .eq(SysLlmModel::getModelType, modelType)
                        .eq(SysLlmModel::getEnabled, 1)
                        .orderByAsc(SysLlmModel::getSortOrder));
    }

    @Override
    public void testModelConnectivity(String code) {
        SysLlmModel model = getEnabledByCode(code);
        if (model == null) {
            throw new BusinessException(404, "模型不存在或未启用: " + code);
        }
        try {
            // 轻量探活：关闭思考模式，避免健康检查产生大量 token
            llmDispatchService.probe(code);
        } catch (Exception e) {
            throw new BusinessException(500, "模型连通失败: " + e.getMessage());
        }
    }

    private SysLlmModel requireModel(Long id) {
        SysLlmModel model = sysLlmModelMapper.selectById(id);
        if (model == null) {
            throw new BusinessException(404, "模型不存在");
        }
        return model;
    }
}
