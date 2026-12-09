package com.marketing.generator.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.marketing.generator.dto.PromptExperimentDTO;
import com.marketing.generator.entity.PromptExposure;
import com.marketing.generator.entity.PromptExperiment;
import com.marketing.generator.entity.PromptVariant;
import com.marketing.generator.mapper.PromptExposureMapper;
import com.marketing.generator.mapper.PromptExperimentMapper;
import com.marketing.generator.mapper.PromptVariantMapper;
import com.marketing.generator.service.PromptExperimentService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;

/**
 * A/B 实验实现：加权随机 + 用户稳定哈希。
 */
@Slf4j
@Service
public class PromptExperimentServiceImpl implements PromptExperimentService {

    private final PromptExperimentMapper experimentMapper;
    private final PromptVariantMapper variantMapper;
    private final PromptExposureMapper exposureMapper;

    public PromptExperimentServiceImpl(PromptExperimentMapper experimentMapper,
                                       PromptVariantMapper variantMapper,
                                       PromptExposureMapper exposureMapper) {
        this.experimentMapper = experimentMapper;
        this.variantMapper = variantMapper;
        this.exposureMapper = exposureMapper;
    }

    @Override
    public List<PromptExperiment> list(String promptCode) {
        LambdaQueryWrapper<PromptExperiment> wrapper = new LambdaQueryWrapper<PromptExperiment>()
                .orderByDesc(PromptExperiment::getId);
        if (StringUtils.hasText(promptCode)) {
            wrapper.eq(PromptExperiment::getPromptCode, promptCode);
        }
        return experimentMapper.selectList(wrapper);
    }

    @Override
    public List<PromptVariant> variants(Long experimentId) {
        return listVariants(experimentId);
    }

    @Override
    public PromptExperiment create(PromptExperimentDTO dto) {
        PromptExperiment experiment = new PromptExperiment();
        experiment.setPromptCode(dto.getPromptCode());
        experiment.setName(dto.getName());
        experiment.setDescription(dto.getDescription());
        experiment.setStatus("running");
        experiment.setCreatedAt(LocalDateTime.now());
        experiment.setUpdatedAt(LocalDateTime.now());
        experimentMapper.insert(experiment);
        for (PromptExperimentDTO.VariantDTO item : dto.getVariants()) {
            PromptVariant variant = new PromptVariant();
            variant.setExperimentId(experiment.getId());
            variant.setVariantKey(item.getVariantKey());
            variant.setContent(item.getContent());
            variant.setWeight(item.getWeight() == null ? 50 : item.getWeight());
            variant.setIsControl(Boolean.TRUE.equals(item.getControl()) ? 1 : 0);
            variant.setCreatedAt(LocalDateTime.now());
            variantMapper.insert(variant);
        }
        return experiment;
    }

    @Override
    public void updateStatus(Long id, String status) {
        if (!"running".equals(status) && !"stopped".equals(status) && !"draft".equals(status)) {
            throw new com.marketing.generator.common.BusinessException(400, "无效状态: " + status);
        }
        PromptExperiment update = new PromptExperiment();
        update.setId(id);
        update.setStatus(status);
        update.setUpdatedAt(LocalDateTime.now());
        experimentMapper.updateById(update);
    }

    @Override
    public Map<String, Long> exposureStats(Long experimentId) {
        Map<String, Long> stats = new java.util.LinkedHashMap<>();
        List<PromptVariant> variants = listVariants(experimentId);
        for (PromptVariant variant : variants) {
            Long count = exposureMapper.selectCount(new LambdaQueryWrapper<PromptExposure>()
                    .eq(PromptExposure::getExperimentId, experimentId)
                    .eq(PromptExposure::getVariantId, variant.getId()));
            stats.put(variant.getVariantKey(), count == null ? 0L : count);
        }
        return stats;
    }

    @Override
    public String apply(String promptCode, String baseContent, Long userId, Long genTaskId) {
        PromptExperiment experiment = findRunning(promptCode);
        if (experiment == null) {
            return baseContent;
        }
        List<PromptVariant> variants = listVariants(experiment.getId());
        PromptVariant variant = pick(variants, userId);
        if (variant == null || !StringUtils.hasText(variant.getContent())) {
            return baseContent;
        }
        recordExposure(experiment, variant, promptCode, userId, genTaskId);
        return variant.getContent();
    }

    @Override
    public String preview(String promptCode, String baseContent, Long userId) {
        PromptExperiment experiment = findRunning(promptCode);
        if (experiment == null) {
            return baseContent;
        }
        PromptVariant variant = pick(listVariants(experiment.getId()), userId);
        return variant != null && StringUtils.hasText(variant.getContent())
                ? variant.getContent() : baseContent;
    }

    private PromptExperiment findRunning(String promptCode) {
        if (!StringUtils.hasText(promptCode)) {
            return null;
        }
        try {
            return experimentMapper.selectOne(new LambdaQueryWrapper<PromptExperiment>()
                    .eq(PromptExperiment::getPromptCode, promptCode)
                    .eq(PromptExperiment::getStatus, "running")
                    .orderByDesc(PromptExperiment::getId)
                    .last("LIMIT 1"));
        } catch (Exception e) {
            log.warn("读取 A/B 实验失败, promptCode={}: {}", promptCode, e.getMessage());
            return null;
        }
    }

    private List<PromptVariant> listVariants(Long experimentId) {
        return variantMapper.selectList(new LambdaQueryWrapper<PromptVariant>()
                .eq(PromptVariant::getExperimentId, experimentId)
                .orderByAsc(PromptVariant::getId));
    }

    /**
     * 加权选择。userId 非空时使用稳定哈希，保证同一用户命中同一变体。
     */
    private PromptVariant pick(List<PromptVariant> variants, Long userId) {
        if (variants == null || variants.isEmpty()) {
            return null;
        }
        int total = 0;
        for (PromptVariant variant : variants) {
            total += weightOf(variant);
        }
        if (total <= 0) {
            return variants.get(0);
        }
        int point;
        if (userId != null) {
            point = Math.floorMod(Long.hashCode(userId), total);
        } else {
            point = ThreadLocalRandom.current().nextInt(total);
        }
        int cursor = 0;
        for (PromptVariant variant : variants) {
            cursor += weightOf(variant);
            if (point < cursor) {
                return variant;
            }
        }
        return variants.get(variants.size() - 1);
    }

    private int weightOf(PromptVariant variant) {
        return variant.getWeight() == null || variant.getWeight() <= 0 ? 1 : variant.getWeight();
    }

    private void recordExposure(PromptExperiment experiment, PromptVariant variant,
                                String promptCode, Long userId, Long genTaskId) {
        try {
            PromptExposure exposure = new PromptExposure();
            exposure.setExperimentId(experiment.getId());
            exposure.setVariantId(variant.getId());
            exposure.setPromptCode(promptCode);
            exposure.setUserId(userId);
            exposure.setGenTaskId(genTaskId);
            exposure.setCreatedAt(LocalDateTime.now());
            exposureMapper.insert(exposure);
        } catch (Exception e) {
            log.debug("记录 A/B 曝光失败: {}", e.getMessage());
        }
    }
}
