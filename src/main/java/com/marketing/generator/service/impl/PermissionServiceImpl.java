package com.marketing.generator.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.marketing.generator.common.BusinessException;
import com.marketing.generator.dto.PermissionUpsertDTO;
import com.marketing.generator.dto.PermissionVO;
import com.marketing.generator.entity.SysPermission;
import com.marketing.generator.entity.SysRolePermission;
import com.marketing.generator.entity.SysUserPermission;
import com.marketing.generator.mapper.SysPermissionMapper;
import com.marketing.generator.mapper.SysRolePermissionMapper;
import com.marketing.generator.mapper.SysUserPermissionMapper;
import com.marketing.generator.service.PermissionService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.CollectionUtils;
import org.springframework.util.StringUtils;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

@Service
public class PermissionServiceImpl implements PermissionService {

    private final SysPermissionMapper sysPermissionMapper;
    private final SysUserPermissionMapper sysUserPermissionMapper;
    private final SysRolePermissionMapper sysRolePermissionMapper;

    public PermissionServiceImpl(SysPermissionMapper sysPermissionMapper,
                                 SysUserPermissionMapper sysUserPermissionMapper,
                                 SysRolePermissionMapper sysRolePermissionMapper) {
        this.sysPermissionMapper = sysPermissionMapper;
        this.sysUserPermissionMapper = sysUserPermissionMapper;
        this.sysRolePermissionMapper = sysRolePermissionMapper;
    }

    @Override
    public List<PermissionVO> listAll() {
        List<SysPermission> permissions = sysPermissionMapper.selectList(
                new LambdaQueryWrapper<SysPermission>().eq(SysPermission::getPlatform, "管理后台"));
        return permissions.stream().map(this::toVO).collect(Collectors.toList());
    }

    @Override
    public List<PermissionVO> listByPlatform(String platform) {
        List<SysPermission> permissions = sysPermissionMapper.selectList(
                new LambdaQueryWrapper<SysPermission>().eq(SysPermission::getPlatform, platform)
                        .orderByAsc(SysPermission::getCode));
        return permissions.stream().map(this::toVO).collect(Collectors.toList());
    }

    @Override
    public Page<PermissionVO> page(long current, long size, String platform, String keyword) {
        Page<SysPermission> modelPage = new Page<>(Math.max(1, current), size <= 0 ? 10 : size);
        LambdaQueryWrapper<SysPermission> wrapper = new LambdaQueryWrapper<>();
        if (StringUtils.hasText(platform)) {
            wrapper.eq(SysPermission::getPlatform, platform);
        }
        if (StringUtils.hasText(keyword)) {
            String value = keyword.trim();
            wrapper.and(w -> w.like(SysPermission::getCode, value)
                    .or().like(SysPermission::getName, value)
                    .or().like(SysPermission::getDescription, value));
        }
        wrapper.orderByAsc(SysPermission::getPlatform).orderByAsc(SysPermission::getCode);
        sysPermissionMapper.selectPage(modelPage, wrapper);
        Page<PermissionVO> result = new Page<>(modelPage.getCurrent(), modelPage.getSize(), modelPage.getTotal());
        result.setRecords(modelPage.getRecords().stream().map(this::toVO).collect(Collectors.toList()));
        return result;
    }

    @Override
    public Long create(PermissionUpsertDTO dto) {
        String code = dto.getCode().trim();
        Long exists = sysPermissionMapper.selectCount(new LambdaQueryWrapper<SysPermission>()
                .eq(SysPermission::getCode, code));
        if (exists != null && exists > 0) {
            throw new BusinessException(400, "权限编码已存在: " + code);
        }
        SysPermission permission = new SysPermission();
        permission.setCode(code);
        permission.setName(dto.getName());
        permission.setDescription(dto.getDescription());
        permission.setPlatform(StringUtils.hasText(dto.getPlatform()) ? dto.getPlatform() : "用户端");
        sysPermissionMapper.insert(permission);
        return permission.getId();
    }

    @Override
    public void update(Long id, PermissionUpsertDTO dto) {
        SysPermission permission = sysPermissionMapper.selectById(id);
        if (permission == null) {
            throw new BusinessException(404, "权限点不存在");
        }
        String code = dto.getCode().trim();
        Long exists = sysPermissionMapper.selectCount(new LambdaQueryWrapper<SysPermission>()
                .eq(SysPermission::getCode, code)
                .ne(SysPermission::getId, id));
        if (exists != null && exists > 0) {
            throw new BusinessException(400, "权限编码已存在: " + code);
        }
        permission.setCode(code);
        permission.setName(dto.getName());
        permission.setDescription(dto.getDescription());
        if (StringUtils.hasText(dto.getPlatform())) {
            permission.setPlatform(dto.getPlatform());
        }
        sysPermissionMapper.updateById(permission);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void delete(Long id) {
        SysPermission permission = sysPermissionMapper.selectById(id);
        if (permission == null) {
            throw new BusinessException(404, "权限点不存在");
        }
        Long userRefs = sysUserPermissionMapper.selectCount(new LambdaQueryWrapper<SysUserPermission>()
                .eq(SysUserPermission::getPermissionId, id));
        Long roleRefs = sysRolePermissionMapper.selectCount(new LambdaQueryWrapper<SysRolePermission>()
                .eq(SysRolePermission::getPermissionId, id));
        if ((userRefs != null && userRefs > 0) || (roleRefs != null && roleRefs > 0)) {
            throw new BusinessException(409, "该权限点已被用户或角色引用，请先解除授权后再删除");
        }
        sysPermissionMapper.deleteById(id);
    }

    @Override
    public List<String> getPermissionCodesByUserId(Long userId) {
        return sysUserPermissionMapper.selectPermissionCodesByUserId(userId);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void grantPermissions(Long userId, List<String> codes) {
        sysUserPermissionMapper.delete(new LambdaQueryWrapper<SysUserPermission>()
                .eq(SysUserPermission::getUserId, userId));
        if (CollectionUtils.isEmpty(codes)) {
            return;
        }
        List<String> distinctCodes = new ArrayList<>(new HashSet<>(codes));
        List<SysPermission> permissions = sysPermissionMapper.selectList(new LambdaQueryWrapper<SysPermission>()
                .in(SysPermission::getCode, distinctCodes));
        Set<String> existingCodes = permissions.stream()
                .map(SysPermission::getCode)
                .collect(Collectors.toSet());
        for (String code : distinctCodes) {
            if (!existingCodes.contains(code)) {
                throw new BusinessException(400, "权限编码无效: " + code);
            }
        }
        for (SysPermission permission : permissions) {
            SysUserPermission userPermission = new SysUserPermission();
            userPermission.setUserId(userId);
            userPermission.setPermissionId(permission.getId());
            sysUserPermissionMapper.insert(userPermission);
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void mergePermissions(Long userId, List<String> codes) {
        if (CollectionUtils.isEmpty(codes)) {
            return;
        }
        // 只查 sys_user_permission 手动授权，避免把会员等级权限固化到手动授权表
        List<String> existingCodes = sysUserPermissionMapper.selectManualPermissionCodesByUserId(userId);
        Set<String> existingSet = new HashSet<>(existingCodes);

        // 过滤出需要新增的权限码（已有的不重复插入，不覆盖）
        List<String> toAdd = codes.stream()
                .filter(code -> !existingSet.contains(code))
                .collect(Collectors.toList());
        if (toAdd.isEmpty()) {
            return;
        }

        // 批量查询权限码对应的 permission 记录
        List<SysPermission> permissions = sysPermissionMapper.selectList(
                new LambdaQueryWrapper<SysPermission>().in(SysPermission::getCode, toAdd));
        if (permissions.isEmpty()) {
            return;
        }
        for (SysPermission permission : permissions) {
            SysUserPermission userPermission = new SysUserPermission();
            userPermission.setUserId(userId);
            userPermission.setPermissionId(permission.getId());
            sysUserPermissionMapper.insert(userPermission);
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void revokePermissions(Long userId, List<String> codes) {
        if (CollectionUtils.isEmpty(codes)) {
            return;
        }
        // 查权限码对应的 permission_id
        List<SysPermission> permissions = sysPermissionMapper.selectList(
                new LambdaQueryWrapper<SysPermission>().in(SysPermission::getCode, codes));
        if (permissions.isEmpty()) {
            return;
        }
        List<Long> permissionIds = permissions.stream()
                .map(SysPermission::getId)
                .collect(Collectors.toList());
        // 从 sys_user_permission 手动授权表删除 (user_id + permission_id IN (...))
        sysUserPermissionMapper.delete(new LambdaQueryWrapper<SysUserPermission>()
                .eq(SysUserPermission::getUserId, userId)
                .in(SysUserPermission::getPermissionId, permissionIds));
    }

    @Override
    public List<PermissionVO> getUserPermissions(Long userId) {
        List<String> codes = sysUserPermissionMapper.selectPermissionCodesByUserId(userId);
        if (CollectionUtils.isEmpty(codes)) {
            return new ArrayList<>();
        }
        List<SysPermission> permissions = sysPermissionMapper.selectList(new LambdaQueryWrapper<SysPermission>()
                .in(SysPermission::getCode, codes));
        return permissions.stream().map(this::toVO).collect(Collectors.toList());
    }

    private PermissionVO toVO(SysPermission permission) {
        PermissionVO vo = new PermissionVO();
        vo.setId(permission.getId());
        vo.setCode(permission.getCode());
        vo.setName(permission.getName());
        vo.setDescription(permission.getDescription());
        vo.setPlatform(permission.getPlatform());
        return vo;
    }
}
