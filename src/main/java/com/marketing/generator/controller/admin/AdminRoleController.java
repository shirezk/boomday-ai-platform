package com.marketing.generator.controller.admin;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.marketing.generator.common.BusinessException;
import com.marketing.generator.common.Result;
import com.marketing.generator.dto.RoleVO;
import com.marketing.generator.entity.SysAdminRole;
import com.marketing.generator.entity.SysPermission;
import com.marketing.generator.entity.SysRole;
import com.marketing.generator.entity.SysRolePermission;
import com.marketing.generator.entity.SysUser;
import com.marketing.generator.entity.SysUserRole;
import com.marketing.generator.mapper.SysAdminRoleMapper;
import com.marketing.generator.mapper.SysPermissionMapper;
import com.marketing.generator.mapper.SysRoleMapper;
import com.marketing.generator.mapper.SysRolePermissionMapper;
import com.marketing.generator.mapper.SysUserMapper;
import com.marketing.generator.mapper.SysUserRoleMapper;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.*;

import java.util.*;
import java.util.stream.Collectors;

@Tag(name = "角色管理")
@RestController
@RequestMapping("/api/admin/roles")
@SecurityRequirement(name = "Bearer JWT")
public class AdminRoleController {

    private final SysRoleMapper sysRoleMapper;
    private final SysRolePermissionMapper sysRolePermissionMapper;
    private final SysPermissionMapper sysPermissionMapper;
    private final SysUserRoleMapper sysUserRoleMapper;
    private final SysUserMapper sysUserMapper;
    private final SysAdminRoleMapper sysAdminRoleMapper;

    public AdminRoleController(SysRoleMapper sysRoleMapper,
                               SysRolePermissionMapper sysRolePermissionMapper,
                               SysPermissionMapper sysPermissionMapper,
                               SysUserRoleMapper sysUserRoleMapper,
                               SysUserMapper sysUserMapper,
                               SysAdminRoleMapper sysAdminRoleMapper) {
        this.sysRoleMapper = sysRoleMapper;
        this.sysRolePermissionMapper = sysRolePermissionMapper;
        this.sysPermissionMapper = sysPermissionMapper;
        this.sysUserRoleMapper = sysUserRoleMapper;
        this.sysUserMapper = sysUserMapper;
        this.sysAdminRoleMapper = sysAdminRoleMapper;
    }

    @Operation(summary = "角色列表")
    @GetMapping
    public Result<List<RoleVO>> list() {
        List<SysRole> roles = sysRoleMapper.selectList(
                new LambdaQueryWrapper<SysRole>().orderByAsc(SysRole::getId));
        List<SysRolePermission> allRps = sysRolePermissionMapper.selectList(null);
        Map<Long, List<Long>> permMap = allRps.stream()
                .collect(Collectors.groupingBy(SysRolePermission::getRoleId,
                        Collectors.mapping(SysRolePermission::getPermissionId, Collectors.toList())));
        List<RoleVO> voList = roles.stream().map(r -> toVO(r, permMap.getOrDefault(r.getId(), Collections.emptyList()))).collect(Collectors.toList());
        return Result.success(voList);
    }

    @Operation(summary = "创建角色")
    @PostMapping
    public Result<Long> create(@RequestBody SysRole role) {
        if (role.getCode() == null || role.getCode().isBlank()) {
            throw new BusinessException(400, "角色编码不能为空");
        }
        Long count = sysRoleMapper.selectCount(new LambdaQueryWrapper<SysRole>().eq(SysRole::getCode, role.getCode()));
        if (count != null && count > 0) {
            throw new BusinessException(400, "角色编码已存在");
        }
        sysRoleMapper.insert(role);
        return Result.success(role.getId());
    }

    @Operation(summary = "更新角色")
    @PutMapping("/{id}")
    public Result<Void> update(@PathVariable Long id, @RequestBody SysRole role) {
        SysRole exists = sysRoleMapper.selectById(id);
        if (exists == null) {
            throw new BusinessException(404, "角色不存在");
        }
        String newCode = role.getCode();
        if (newCode != null && !newCode.isBlank() && !newCode.equals(exists.getCode())) {
            // 系统内置超级管理员角色编码不允许变更
            if ("super_admin".equals(exists.getCode())) {
                throw new BusinessException(400, "超级管理员角色编码不可修改");
            }
            Long count = sysRoleMapper.selectCount(new LambdaQueryWrapper<SysRole>()
                    .eq(SysRole::getCode, newCode)
                    .ne(SysRole::getId, id));
            if (count != null && count > 0) {
                throw new BusinessException(400, "角色编码已存在");
            }
        }
        role.setId(id);
        sysRoleMapper.updateById(role);
        return Result.success();
    }

    @Operation(summary = "删除角色")
    @DeleteMapping("/{id}")
    public Result<Void> delete(@PathVariable Long id) {
        SysRole role = sysRoleMapper.selectById(id);
        if (role == null) {
            throw new BusinessException(404, "角色不存在");
        }
        if ("super_admin".equals(role.getCode())) {
            throw new BusinessException(400, "超级管理员角色不可删除");
        }
        sysRolePermissionMapper.delete(new LambdaQueryWrapper<SysRolePermission>().eq(SysRolePermission::getRoleId, id));
        sysUserRoleMapper.delete(new LambdaQueryWrapper<SysUserRole>().eq(SysUserRole::getRoleId, id));
        // 管理后台管理员同样引用该角色，需一并清理，避免残留授权
        sysAdminRoleMapper.delete(new LambdaQueryWrapper<SysAdminRole>().eq(SysAdminRole::getRoleId, id));
        sysRoleMapper.deleteById(id);
        return Result.success();
    }

    @Operation(summary = "获取角色的权限ID列表")
    @GetMapping("/{id}/permissions")
    public Result<List<Long>> getRolePermissions(@PathVariable Long id) {
        List<SysRolePermission> rps = sysRolePermissionMapper.selectList(
                new LambdaQueryWrapper<SysRolePermission>().eq(SysRolePermission::getRoleId, id));
        return Result.success(rps.stream().map(SysRolePermission::getPermissionId).collect(Collectors.toList()));
    }

    @Operation(summary = "分配角色权限")
    @PutMapping("/{id}/permissions")
    public Result<Void> assignPermissions(@PathVariable Long id, @RequestBody List<Long> permissionIds) {
        sysRolePermissionMapper.delete(new LambdaQueryWrapper<SysRolePermission>().eq(SysRolePermission::getRoleId, id));
        if (permissionIds != null) {
            for (Long pid : permissionIds) {
                SysRolePermission rp = new SysRolePermission();
                rp.setRoleId(id);
                rp.setPermissionId(pid);
                sysRolePermissionMapper.insert(rp);
            }
        }
        return Result.success();
    }

    @Operation(summary = "获取用户的角色ID列表")
    @GetMapping("/user/{userId}")
    public Result<List<Long>> getUserRoles(@PathVariable Long userId) {
        List<SysUserRole> urs = sysUserRoleMapper.selectList(
                new LambdaQueryWrapper<SysUserRole>().eq(SysUserRole::getUserId, userId));
        return Result.success(urs.stream().map(SysUserRole::getRoleId).collect(Collectors.toList()));
    }

    @Operation(summary = "为用户分配角色")
    @PutMapping("/user/{userId}")
    public Result<Void> assignUserRoles(@PathVariable Long userId, @RequestBody List<Long> roleIds) {
        sysUserRoleMapper.delete(new LambdaQueryWrapper<SysUserRole>().eq(SysUserRole::getUserId, userId));
        if (roleIds != null) {
            for (Long rid : roleIds) {
                SysUserRole ur = new SysUserRole();
                ur.setUserId(userId);
                ur.setRoleId(rid);
                sysUserRoleMapper.insert(ur);
            }
        }
        return Result.success();
    }

    private RoleVO toVO(SysRole role, List<Long> permissionIds) {
        RoleVO vo = new RoleVO();
        vo.setId(role.getId());
        vo.setCode(role.getCode());
        vo.setName(role.getName());
        vo.setDescription(role.getDescription());
        vo.setCreateTime(role.getCreateTime());
        vo.setPermissionIds(permissionIds);
        vo.setPermissionCount(permissionIds.size());
        return vo;
    }
}
