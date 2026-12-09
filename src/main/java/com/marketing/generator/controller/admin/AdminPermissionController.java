package com.marketing.generator.controller.admin;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.marketing.generator.common.Result;
import com.marketing.generator.dto.PermissionUpsertDTO;
import com.marketing.generator.dto.PermissionVO;
import com.marketing.generator.service.PermissionService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@Tag(name = "权限管理")
@SecurityRequirement(name = "Bearer JWT")
@RestController
@RequestMapping("/api/admin")
public class AdminPermissionController {

    private final PermissionService permissionService;

    public AdminPermissionController(PermissionService permissionService) {
        this.permissionService = permissionService;
    }

    @Operation(summary = "查询全部权限", description = "返回系统所有权限列表(管理后台平台)")
    @GetMapping("/permissions")
    public Result<List<PermissionVO>> listAll() {
        return Result.success(permissionService.listAll());
    }

    @Operation(summary = "查询用户端权限", description = "返回用户端平台的权限列表，用于给用户分配功能权限")
    @GetMapping("/permissions/user-side")
    public Result<List<PermissionVO>> listUserSide() {
        return Result.success(permissionService.listByPlatform("用户端"));
    }

    @Operation(summary = "权限点分页", description = "支持按平台与关键字筛选权限点字典")
    @GetMapping("/permissions/page")
    public Result<Page<PermissionVO>> page(
            @Parameter(description = "页码") @RequestParam(defaultValue = "1") long current,
            @Parameter(description = "每页条数") @RequestParam(defaultValue = "10") long size,
            @Parameter(description = "平台") @RequestParam(required = false) String platform,
            @Parameter(description = "关键字：编码/名称/描述") @RequestParam(required = false) String keyword) {
        return Result.success(permissionService.page(current, size, platform, keyword));
    }

    @Operation(summary = "新增权限点")
    @PostMapping("/permissions")
    public Result<Long> create(@RequestBody @Valid PermissionUpsertDTO dto) {
        return Result.success(permissionService.create(dto));
    }

    @Operation(summary = "更新权限点")
    @PutMapping("/permissions/{id}")
    public Result<Void> update(@Parameter(description = "权限点ID") @PathVariable Long id,
                               @RequestBody @Valid PermissionUpsertDTO dto) {
        permissionService.update(id, dto);
        return Result.success();
    }

    @Operation(summary = "删除权限点", description = "已被用户或角色引用时禁止删除")
    @DeleteMapping("/permissions/{id}")
    public Result<Void> delete(@Parameter(description = "权限点ID") @PathVariable Long id) {
        permissionService.delete(id);
        return Result.success();
    }

    @Operation(summary = "查询用户已授权权限", description = "返回指定用户已授权的权限列表")
    @GetMapping("/users/{id}/permissions")
    public Result<List<PermissionVO>> getUserPermissions(@Parameter(description = "用户ID") @PathVariable Long id) {
        return Result.success(permissionService.getUserPermissions(id));
    }

    @Operation(summary = "覆盖式授权用户权限", description = "先删除用户所有权限，再按权限编码列表重新授权")
    @PutMapping("/users/{id}/permissions")
    public Result<Void> grantPermissions(@Parameter(description = "用户ID") @PathVariable Long id,
                                         @RequestBody List<String> codes) {
        permissionService.grantPermissions(id, codes);
        return Result.success();
    }
}
