package com.marketing.generator.controller.admin;

import com.marketing.generator.common.Result;
import com.marketing.generator.dto.UserLlmAssignDTO;
import com.marketing.generator.entity.SysLlmModel;
import com.marketing.generator.service.SysUserModelService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

@Tag(name = "用户大模型授权管理")
@SecurityRequirement(name = "Bearer JWT")
@RestController
@RequestMapping("/api/admin/users/{userId}/models")
public class AdminUserModelController {

    private final SysUserModelService sysUserModelService;

    public AdminUserModelController(SysUserModelService sysUserModelService) {
        this.sysUserModelService = sysUserModelService;
    }

    @Operation(summary = "查询用户模型授权详情", description = "返回 membershipModels(会员等级模型) 与 userModels(手动分配模型) 两个列表")
    @GetMapping
    public Result<Map<String, List<SysLlmModel>>> list(@Parameter(description = "用户ID") @PathVariable Long userId) {
        return Result.success(sysUserModelService.getUserModelDetail(userId));
    }

    @Operation(summary = "批量授予用户模型权限", description = "接受 {modelIds: [1,2,3]} body，批量授予模型权限(已存在的跳过)")
    @PostMapping
    public Result<Void> grant(@Parameter(description = "用户ID") @PathVariable Long userId,
                              @RequestBody UserLlmAssignDTO dto) {
        sysUserModelService.grantModels(userId, dto == null ? null : dto.getModelIds());
        return Result.success();
    }

    @Operation(summary = "撤销用户单个模型权限", description = "撤销指定用户的单个模型授权")
    @DeleteMapping("/{modelId}")
    public Result<Void> revoke(@Parameter(description = "用户ID") @PathVariable Long userId,
                               @Parameter(description = "模型ID") @PathVariable Long modelId) {
        sysUserModelService.revokeModel(userId, modelId);
        return Result.success();
    }
}
