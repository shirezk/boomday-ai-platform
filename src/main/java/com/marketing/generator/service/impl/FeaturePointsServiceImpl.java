package com.marketing.generator.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.marketing.generator.entity.FeaturePoints;
import com.marketing.generator.mapper.FeaturePointsMapper;
import com.marketing.generator.service.FeaturePointsService;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
public class FeaturePointsServiceImpl implements FeaturePointsService {

    private final FeaturePointsMapper featurePointsMapper;

    public FeaturePointsServiceImpl(FeaturePointsMapper featurePointsMapper) {
        this.featurePointsMapper = featurePointsMapper;
    }

    @Override
    public int getCost(String featureCode) {
        FeaturePoints fp = featurePointsMapper.selectOne(
                new LambdaQueryWrapper<FeaturePoints>()
                        .eq(FeaturePoints::getFeatureCode, featureCode)
                        .eq(FeaturePoints::getEnabled, 1)
                        .last("LIMIT 1"));
        if (fp == null || fp.getPointsCost() == null) {
            return 0;
        }
        return fp.getPointsCost();
    }

    @Override
    public boolean isFeatureEnabled(String featureCode) {
        if (featureCode == null || featureCode.isBlank()) {
            return false;
        }
        Long count = featurePointsMapper.selectCount(
                new LambdaQueryWrapper<FeaturePoints>()
                        .eq(FeaturePoints::getFeatureCode, featureCode)
                        .eq(FeaturePoints::getEnabled, 1));
        return count != null && count > 0;
    }

    @Override
    public List<FeaturePoints> listEnabled() {
        return featurePointsMapper.selectList(
                new LambdaQueryWrapper<FeaturePoints>()
                        .eq(FeaturePoints::getEnabled, 1)
                        .orderByAsc(FeaturePoints::getModule)
                        .orderByAsc(FeaturePoints::getId));
    }
}
