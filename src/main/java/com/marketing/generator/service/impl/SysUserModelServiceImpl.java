package com.marketing.generator.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.marketing.generator.entity.SysLlmModel;
import com.marketing.generator.entity.SysUser;
import com.marketing.generator.entity.SysUserModel;
import com.marketing.generator.mapper.SysLlmModelMapper;
import com.marketing.generator.mapper.SysUserMapper;
import com.marketing.generator.mapper.SysUserModelMapper;
import com.marketing.generator.service.MembershipBenefitService;
import com.marketing.generator.service.SysUserModelService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.CollectionUtils;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 用户-大模型手动授权服务实现。
 *
 * <p>用户最终可用模型 = 会员等级模型 ∪ 手动分配模型，去重后返回。</p>
 */
@Slf4j
@Service
public class SysUserModelServiceImpl implements SysUserModelService {

    private final SysUserModelMapper sysUserModelMapper;
    private final MembershipBenefitService membershipBenefitService;
    private final SysUserMapper sysUserMapper;
    private final SysLlmModelMapper sysLlmModelMapper;

    public SysUserModelServiceImpl(SysUserModelMapper sysUserModelMapper,
                                   MembershipBenefitService membershipBenefitService,
                                   SysUserMapper sysUserMapper,
                                   SysLlmModelMapper sysLlmModelMapper) {
        this.sysUserModelMapper = sysUserModelMapper;
        this.membershipBenefitService = membershipBenefitService;
        this.sysUserMapper = sysUserMapper;
        this.sysLlmModelMapper = sysLlmModelMapper;
    }

    @Override
    public List<Long> getUserModelIds(Long userId) {
        if (userId == null) {
            return new ArrayList<>();
        }
        List<Long> ids = sysUserModelMapper.selectModelIdsByUserId(userId);
        return ids == null ? new ArrayList<>() : ids;
    }

    @Override
    public List<Long> getUserAvailableModelIds(Long userId) {
        // 1. 获取用户会员等级
        SysUser user = sysUserMapper.selectById(userId);
        Integer level = user != null ? user.getMembershipLevel() : 1;
        if (level == null) {
            level = 1;
        }
        // 2. 获取会员等级模型
        List<Long> membershipModelIds = membershipBenefitService.getModelIds(level);
        // 3. 获取手动分配模型
        List<Long> userModelIds = sysUserModelMapper.selectModelIdsByUserId(userId);
        // 4. UNION 去重
        Set<Long> allIds = new HashSet<>();
        if (membershipModelIds != null) {
            allIds.addAll(membershipModelIds);
        }
        if (userModelIds != null) {
            allIds.addAll(userModelIds);
        }
        return new ArrayList<>(allIds);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void grantModels(Long userId, List<Long> modelIds) {
        if (userId == null) {
            return;
        }
        // 以传入列表为准做全量覆盖：先清理旧的手动授权，再写入新列表，
        // 支持管理员在弹窗中取消勾选（原先仅增量插入，取消勾选不生效）。
        sysUserModelMapper.delete(new LambdaQueryWrapper<SysUserModel>()
                .eq(SysUserModel::getUserId, userId));
        if (CollectionUtils.isEmpty(modelIds)) {
            log.info("用户 {} 手动模型授权已清空", userId);
            return;
        }
        Set<Long> inserted = new HashSet<>();
        for (Long modelId : modelIds) {
            if (modelId == null || !inserted.add(modelId)) {
                continue;
            }
            SysUserModel entity = new SysUserModel();
            entity.setUserId(userId);
            entity.setModelId(modelId);
            sysUserModelMapper.insert(entity);
        }
        log.info("用户 {} 批量授予模型权限完成: {}", userId, modelIds);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void revokeModel(Long userId, Long modelId) {
        if (userId == null || modelId == null) {
            return;
        }
        sysUserModelMapper.delete(new LambdaQueryWrapper<SysUserModel>()
                .eq(SysUserModel::getUserId, userId)
                .eq(SysUserModel::getModelId, modelId));
        log.info("用户 {} 撤销模型权限: {}", userId, modelId);
    }

    @Override
    public Map<String, List<SysLlmModel>> getUserModelDetail(Long userId) {
        Map<String, List<SysLlmModel>> result = new LinkedHashMap<>();
        result.put("membershipModels", new ArrayList<>());
        result.put("userModels", new ArrayList<>());

        if (userId == null) {
            return result;
        }

        // 会员等级模型
        SysUser user = sysUserMapper.selectById(userId);
        Integer level = user != null ? user.getMembershipLevel() : 1;
        if (level == null) {
            level = 1;
        }
        List<Long> membershipModelIds = membershipBenefitService.getModelIds(level);
        if (!CollectionUtils.isEmpty(membershipModelIds)) {
            List<SysLlmModel> membershipModels = sysLlmModelMapper.selectList(
                    new LambdaQueryWrapper<SysLlmModel>()
                            .in(SysLlmModel::getId, membershipModelIds)
                            .orderByAsc(SysLlmModel::getSortOrder));
            result.put("membershipModels", membershipModels);
        }

        // 手动分配模型
        List<Long> userModelIds = sysUserModelMapper.selectModelIdsByUserId(userId);
        if (!CollectionUtils.isEmpty(userModelIds)) {
            List<SysLlmModel> userModels = sysLlmModelMapper.selectList(
                    new LambdaQueryWrapper<SysLlmModel>()
                            .in(SysLlmModel::getId, userModelIds)
                            .orderByAsc(SysLlmModel::getSortOrder));
            result.put("userModels", userModels);
        }

        return result;
    }
}
