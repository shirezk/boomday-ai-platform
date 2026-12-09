package com.marketing.generator.controller.admin;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.marketing.generator.common.Result;
import com.marketing.generator.dto.ApiKeyCreateDTO;
import com.marketing.generator.dto.ApiKeyPageQuery;
import com.marketing.generator.dto.ApiKeyUpdateDTO;
import com.marketing.generator.dto.ApiKeyVO;
import com.marketing.generator.service.ApiKeyService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springdoc.core.annotations.ParameterObject;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "第三方API Key管理")
@SecurityRequirement(name = "Bearer JWT")
@RestController
@RequestMapping("/api/admin/api-keys")
public class AdminApiKeyController {

    private final ApiKeyService apiKeyService;

    public AdminApiKeyController(ApiKeyService apiKeyService) {
        this.apiKeyService = apiKeyService;
    }

    @Operation(summary = "创建API Key", description = "创建第三方API Key，明文经AES加密后入库")
    @PostMapping
    public Result<Long> create(@RequestBody @Valid ApiKeyCreateDTO dto) {
        return Result.success(apiKeyService.create(dto));
    }

    @Operation(summary = "更新API Key", description = "更新API Key信息，apiKey为空则不修改，非空则重新加密入库")
    @PutMapping("/{id}")
    public Result<Void> update(@Parameter(description = "API Key ID") @PathVariable Long id,
                               @RequestBody @Valid ApiKeyUpdateDTO dto) {
        apiKeyService.update(id, dto);
        return Result.success();
    }

    @Operation(summary = "分页查询API Key", description = "按provider可选过滤分页，apiKey脱敏返回，不返回明文")
    @GetMapping
    public Result<Page<ApiKeyVO>> page(@ParameterObject ApiKeyPageQuery query) {
        return Result.success(apiKeyService.page(query));
    }

    @Operation(summary = "删除API Key")
    @DeleteMapping("/{id}")
    public Result<Void> delete(@Parameter(description = "API Key ID") @PathVariable Long id) {
        apiKeyService.delete(id);
        return Result.success();
    }

    @Operation(summary = "更新API Key状态", description = "启用/禁用: 1启用 0禁用")
    @PatchMapping("/{id}/status")
    public Result<Void> updateStatus(@Parameter(description = "API Key ID") @PathVariable Long id,
                                     @Parameter(description = "状态: 1启用 0禁用") @RequestParam Integer enabled) {
        apiKeyService.updateStatus(id, enabled);
        return Result.success();
    }
}
