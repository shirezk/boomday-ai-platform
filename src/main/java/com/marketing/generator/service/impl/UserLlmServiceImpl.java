package com.marketing.generator.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.marketing.generator.common.BusinessException;
import com.marketing.generator.dto.LlmModelOptionVO;
import com.marketing.generator.entity.SysLlmModel;
import com.marketing.generator.mapper.SysLlmModelMapper;
import com.marketing.generator.service.SysUserModelService;
import com.marketing.generator.service.UserLlmService;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.CollectionUtils;

import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;

@Service
public class UserLlmServiceImpl implements UserLlmService {

    private final SysLlmModelMapper sysLlmModelMapper;
    private final SysUserModelService sysUserModelService;

    @Value("${app.llm.default-model:deepseek-v4-flash}")
    private String defaultLlmModel;

    public UserLlmServiceImpl(SysLlmModelMapper sysLlmModelMapper,
                              SysUserModelService sysUserModelService) {
        this.sysLlmModelMapper = sysLlmModelMapper;
        this.sysUserModelService = sysUserModelService;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void assign(Long userId, List<Long> modelIds) {
        // per-user 模型分配已废弃，请使用 /api/admin/users/{userId}/models 接口
        throw new UnsupportedOperationException("模型分配请使用 /api/admin/users/{userId}/models 接口");
    }

    @Override
    public List<Long> getAssignedModelIds(Long userId) {
        // 返回用户可用模型ID（会员等级模型 ∪ 手动分配模型）
        return sysUserModelService.getUserAvailableModelIds(userId);
    }

    @Override
    public List<LlmModelOptionVO> getAvailableModels(Long userId) {
        return getAvailableModelsByType(userId, "text");
    }

    @Override
    public List<LlmModelOptionVO> getAvailableModelsByType(Long userId, String modelType) {
        List<Long> modelIds = sysUserModelService.getUserAvailableModelIds(userId);
        if (CollectionUtils.isEmpty(modelIds)) {
            return new ArrayList<>();
        }
        List<SysLlmModel> models = sysLlmModelMapper.selectList(new LambdaQueryWrapper<SysLlmModel>()
                .in(SysLlmModel::getId, modelIds)
                .eq(SysLlmModel::getEnabled, 1)
                .eq(SysLlmModel::getModelType, modelType)
                .orderByAsc(SysLlmModel::getSortOrder));
        List<LlmModelOptionVO> options = models.stream().map(LlmModelOptionVO::from).collect(Collectors.toList());
        // 默认模型置顶，前端未选择时取列表首项即可落到默认模型
        if (defaultLlmModel != null && !defaultLlmModel.isBlank()) {
            options.sort((a, b) -> {
                boolean aDefault = defaultLlmModel.equals(a.getCode());
                boolean bDefault = defaultLlmModel.equals(b.getCode());
                if (aDefault == bDefault) {
                    return 0;
                }
                return aDefault ? -1 : 1;
            });
        }
        return options;
    }

    @Override
    public boolean hasModelAccess(Long userId, String modelCode) {
        try {
            checkModelAccess(userId, modelCode);
            return true;
        } catch (BusinessException e) {
            return false;
        }
    }

    @Override
    public void checkModelAccess(Long userId, String modelCode) {
        SysLlmModel model = sysLlmModelMapper.selectOne(new LambdaQueryWrapper<SysLlmModel>()
                .eq(SysLlmModel::getCode, modelCode)
                .eq(SysLlmModel::getEnabled, 1));
        if (model == null) {
            throw new BusinessException(400, "模型未配置或未启用: " + modelCode);
        }
        List<Long> modelIds = sysUserModelService.getUserAvailableModelIds(userId);
        if (CollectionUtils.isEmpty(modelIds) || !modelIds.contains(model.getId())) {
            throw new BusinessException(403, "当前会员等级不支持使用此模型，请升级会员或联系管理员授权");
        }
    }
}
