package com.marketing.generator.controller.admin;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.marketing.generator.common.BusinessException;
import com.marketing.generator.common.Result;
import com.marketing.generator.common.SecurityUtil;
import com.marketing.generator.entity.SysAdmin;
import com.marketing.generator.entity.SysAdminRole;
import com.marketing.generator.entity.SysRole;
import com.marketing.generator.mapper.SysAdminMapper;
import com.marketing.generator.mapper.SysAdminRoleMapper;
import com.marketing.generator.mapper.SysRoleMapper;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.bind.annotation.*;

import java.util.*;
import java.util.stream.Collectors;

@Tag(name = "管理员管理")
@RestController
@RequestMapping("/api/admin/admins")
@SecurityRequirement(name = "Bearer JWT")
public class AdminAdminController {

    private final SysAdminMapper sysAdminMapper;
    private final SysAdminRoleMapper sysAdminRoleMapper;
    private final SysRoleMapper sysRoleMapper;
    private final PasswordEncoder passwordEncoder;

    public AdminAdminController(SysAdminMapper sysAdminMapper,
                                SysAdminRoleMapper sysAdminRoleMapper,
                                SysRoleMapper sysRoleMapper,
                                PasswordEncoder passwordEncoder) {
        this.sysAdminMapper = sysAdminMapper;
        this.sysAdminRoleMapper = sysAdminRoleMapper;
        this.sysRoleMapper = sysRoleMapper;
        this.passwordEncoder = passwordEncoder;
    }

    @Operation(summary = "管理员分页列表")
    @GetMapping
    public Result<Page<Map<String, Object>>> page(
            @RequestParam(defaultValue = "1") long current,
            @RequestParam(defaultValue = "10") long size,
            @RequestParam(required = false) String keyword) {
        Page<SysAdmin> page = new Page<>(current, size);
        LambdaQueryWrapper<SysAdmin> wrapper = new LambdaQueryWrapper<SysAdmin>()
                .orderByDesc(SysAdmin::getId);
        if (keyword != null && !keyword.isBlank()) {
            wrapper.and(w -> w.like(SysAdmin::getUsername, keyword)
                    .or().like(SysAdmin::getNickname, keyword));
        }
        sysAdminMapper.selectPage(page, wrapper);

        List<SysAdminRole> allArs = sysAdminRoleMapper.selectList(null);
        Map<Long, List<Long>> roleMap = allArs.stream()
                .collect(Collectors.groupingBy(SysAdminRole::getAdminId,
                        Collectors.mapping(SysAdminRole::getRoleId, Collectors.toList())));
        Map<Long, SysRole> roleById = sysRoleMapper.selectList(null).stream()
                .collect(Collectors.toMap(SysRole::getId, r -> r));

        Page<Map<String, Object>> result = new Page<>(page.getCurrent(), page.getSize(), page.getTotal());
        List<Map<String, Object>> records = page.getRecords().stream().map(a -> {
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("id", a.getId());
            item.put("username", a.getUsername());
            item.put("nickname", a.getNickname());
            item.put("status", a.getStatus());
            item.put("createTime", a.getCreateTime());
            List<Long> roleIds = roleMap.getOrDefault(a.getId(), Collections.emptyList());
            item.put("roleIds", roleIds);
            item.put("roles", roleIds.stream()
                    .map(rid -> {
                        SysRole r = roleById.get(rid);
                        if (r == null) return null;
                        Map<String, Object> rm = new LinkedHashMap<>();
                        rm.put("id", r.getId());
                        rm.put("name", r.getName());
                        rm.put("code", r.getCode());
                        return rm;
                    })
                    .filter(Objects::nonNull)
                    .collect(Collectors.toList()));
            return item;
        }).collect(Collectors.toList());
        result.setRecords(records);
        return Result.success(result);
    }

    @Operation(summary = "创建管理员")
    @PostMapping
    public Result<Long> create(@RequestBody Map<String, Object> body) {
        String username = (String) body.get("username");
        String password = (String) body.get("password");
        if (username == null || username.isBlank()) {
            throw new BusinessException(400, "用户名不能为空");
        }
        if (password == null || password.length() < 6) {
            throw new BusinessException(400, "密码至少6位");
        }
        Long count = sysAdminMapper.selectCount(new LambdaQueryWrapper<SysAdmin>().eq(SysAdmin::getUsername, username));
        if (count != null && count > 0) {
            throw new BusinessException(400, "用户名已存在");
        }
        SysAdmin admin = new SysAdmin();
        admin.setUsername(username);
        admin.setPassword(passwordEncoder.encode(password));
        admin.setNickname((String) body.getOrDefault("nickname", username));
        admin.setStatus(body.get("status") != null ? ((Number) body.get("status")).intValue() : 1);
        sysAdminMapper.insert(admin);
        return Result.success(admin.getId());
    }

    @Operation(summary = "更新管理员")
    @PutMapping("/{id}")
    public Result<Void> update(@PathVariable Long id, @RequestBody Map<String, Object> body) {
        SysAdmin admin = sysAdminMapper.selectById(id);
        if (admin == null) {
            throw new BusinessException(404, "管理员不存在");
        }
        if (body.get("nickname") != null) {
            admin.setNickname((String) body.get("nickname"));
        }
        if (body.get("status") != null) {
            admin.setStatus(((Number) body.get("status")).intValue());
        }
        String password = (String) body.get("password");
        if (password != null && !password.isBlank()) {
            admin.setPassword(passwordEncoder.encode(password));
        }
        sysAdminMapper.updateById(admin);
        return Result.success();
    }

    @Operation(summary = "删除管理员")
    @DeleteMapping("/{id}")
    public Result<Void> delete(@PathVariable Long id) {
        if (id.equals(SecurityUtil.currentUserId())) {
            throw new BusinessException(400, "不能删除当前登录的管理员");
        }
        if (isSuperAdmin(id) && countSuperAdmins() <= 1) {
            throw new BusinessException(400, "至少需要保留一个超级管理员");
        }
        sysAdminRoleMapper.delete(new LambdaQueryWrapper<SysAdminRole>().eq(SysAdminRole::getAdminId, id));
        sysAdminMapper.deleteById(id);
        return Result.success();
    }

    @Operation(summary = "更新管理员状态")
    @PatchMapping("/{id}/status")
    public Result<Void> updateStatus(@PathVariable Long id, @RequestParam Integer status) {
        if (Integer.valueOf(0).equals(status) && isSuperAdmin(id) && countSuperAdmins() <= 1) {
            throw new BusinessException(400, "至少需要保留一个启用状态的超级管理员");
        }
        SysAdmin update = new SysAdmin();
        update.setId(id);
        update.setStatus(status);
        sysAdminMapper.updateById(update);
        return Result.success();
    }

    @Operation(summary = "获取管理员的角色ID列表")
    @GetMapping("/{id}/roles")
    public Result<List<Long>> getAdminRoles(@PathVariable Long id) {
        List<SysAdminRole> ars = sysAdminRoleMapper.selectList(
                new LambdaQueryWrapper<SysAdminRole>().eq(SysAdminRole::getAdminId, id));
        return Result.success(ars.stream().map(SysAdminRole::getRoleId).collect(Collectors.toList()));
    }

    @Operation(summary = "为管理员分配角色")
    @PutMapping("/{id}/roles")
    public Result<Void> assignAdminRoles(@PathVariable Long id, @RequestBody List<Long> roleIds) {
        SysRole superRole = findSuperAdminRole();
        boolean stillSuper = superRole != null && roleIds != null && roleIds.contains(superRole.getId());
        if (isSuperAdmin(id) && !stillSuper && countSuperAdmins() <= 1) {
            throw new BusinessException(400, "至少需要保留一个超级管理员");
        }
        sysAdminRoleMapper.delete(new LambdaQueryWrapper<SysAdminRole>().eq(SysAdminRole::getAdminId, id));
        if (roleIds != null) {
            for (Long rid : roleIds) {
                SysAdminRole ar = new SysAdminRole();
                ar.setAdminId(id);
                ar.setRoleId(rid);
                sysAdminRoleMapper.insert(ar);
            }
        }
        return Result.success();
    }

    private SysRole findSuperAdminRole() {
        return sysRoleMapper.selectOne(new LambdaQueryWrapper<SysRole>()
                .eq(SysRole::getCode, "super_admin")
                .last("LIMIT 1"));
    }

    private boolean isSuperAdmin(Long adminId) {
        SysRole superRole = findSuperAdminRole();
        if (superRole == null || adminId == null) {
            return false;
        }
        Long count = sysAdminRoleMapper.selectCount(new LambdaQueryWrapper<SysAdminRole>()
                .eq(SysAdminRole::getAdminId, adminId)
                .eq(SysAdminRole::getRoleId, superRole.getId()));
        return count != null && count > 0;
    }

    private long countSuperAdmins() {
        SysRole superRole = findSuperAdminRole();
        if (superRole == null) {
            return 0;
        }
        Long count = sysAdminRoleMapper.selectCount(new LambdaQueryWrapper<SysAdminRole>()
                .eq(SysAdminRole::getRoleId, superRole.getId()));
        return count == null ? 0 : count;
    }
}
