package com.marketing.generator.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.marketing.generator.entity.MembershipModelType;
import com.marketing.generator.mapper.MembershipModelTypeMapper;
import com.marketing.generator.service.MembershipModelTypeService;
import org.springframework.stereotype.Service;

import java.util.Collections;
import java.util.List;
import java.util.stream.Collectors;

@Service
public class MembershipModelTypeServiceImpl
        extends ServiceImpl<MembershipModelTypeMapper, MembershipModelType>
        implements MembershipModelTypeService {

    @Override
    public List<String> getModelTypesByLevel(Integer level) {
        if (level == null) {
            return Collections.emptyList();
        }
        List<MembershipModelType> list = list(new LambdaQueryWrapper<MembershipModelType>()
                .eq(MembershipModelType::getMembershipLevel, level));
        if (list == null || list.isEmpty()) {
            return Collections.emptyList();
        }
        return list.stream()
                .map(MembershipModelType::getModelType)
                .collect(Collectors.toList());
    }

    @Override
    public boolean isModelTypeAllowed(Integer level, String modelType) {
        if (modelType == null || modelType.isBlank()) {
            return false;
        }
        return getModelTypesByLevel(level).contains(modelType);
    }
}
