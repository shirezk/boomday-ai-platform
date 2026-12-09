package com.marketing.generator.controller.admin;

import cn.hutool.json.JSONUtil;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.marketing.generator.common.BusinessException;
import com.marketing.generator.common.Result;
import com.marketing.generator.dto.PromptCreateDTO;
import com.marketing.generator.dto.PromptPageQuery;
import com.marketing.generator.dto.PromptUpdateDTO;
import com.marketing.generator.dto.PromptVO;
import com.marketing.generator.entity.SysPrompt;
import com.marketing.generator.mapper.SysPromptMapper;
import com.marketing.generator.service.PromptService;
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

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@Tag(name = "提示词配置管理")
@SecurityRequirement(name = "Bearer JWT")
@RestController
@RequestMapping("/api/admin/prompts")
public class AdminPromptController {

    private final PromptService promptService;
    private final SysPromptMapper sysPromptMapper;
    private final com.marketing.generator.mapper.SysAdminMapper sysAdminMapper;

    public AdminPromptController(PromptService promptService, SysPromptMapper sysPromptMapper,
                                 com.marketing.generator.mapper.SysAdminMapper sysAdminMapper) {
        this.promptService = promptService;
        this.sysPromptMapper = sysPromptMapper;
        this.sysAdminMapper = sysAdminMapper;
    }

    @Operation(summary = "创建提示词", description = "创建提示词配置，编码需唯一")
    @PostMapping
    public Result<Long> create(@RequestBody @Valid PromptCreateDTO dto) {
        return Result.success(promptService.create(dto));
    }

    @Operation(summary = "更新提示词", description = "更新提示词配置，字段为空则不修改")
    @PutMapping("/{id}")
    public Result<Void> update(@Parameter(description = "提示词ID") @PathVariable Long id,
                               @RequestBody @Valid PromptUpdateDTO dto) {
        if (dto.getOperator() == null || dto.getOperator().isBlank()) {
            Long adminId = com.marketing.generator.common.SecurityUtil.currentUserId();
            com.marketing.generator.entity.SysAdmin admin =
                    adminId == null ? null : sysAdminMapper.selectById(adminId);
            dto.setOperator(admin == null ? "admin" : admin.getUsername());
        }
        promptService.update(id, dto);
        return Result.success();
    }

    @Operation(summary = "分页查询提示词", description = "按模块/平台/类型/编码可选过滤分页")
    @GetMapping
    public Result<Page<PromptVO>> page(@ParameterObject PromptPageQuery query) {
        return Result.success(promptService.page(query));
    }

    @Operation(summary = "删除提示词")
    @DeleteMapping("/{id}")
    public Result<Void> delete(@Parameter(description = "提示词ID") @PathVariable Long id) {
        promptService.delete(id);
        return Result.success();
    }

    @Operation(summary = "更新提示词状态", description = "启用/禁用: 1启用 0禁用")
    @PatchMapping("/{id}/status")
    public Result<Void> updateStatus(@Parameter(description = "提示词ID") @PathVariable Long id,
                                     @Parameter(description = "状态: 1启用 0禁用") @RequestParam Integer enabled) {
        promptService.updateStatus(id, enabled);
        return Result.success();
    }

    @Operation(summary = "更新发布状态", description = "draft草稿 / published已发布 / offline已下线，仅 published 参与运行时拼装")
    @PatchMapping("/{id}/publish-status")
    public Result<Void> updatePublishStatus(
            @Parameter(description = "提示词ID") @PathVariable Long id,
            @Parameter(description = "发布状态") @RequestParam String status) {
        promptService.updatePublishStatus(id, status);
        return Result.success();
    }

    @Operation(summary = "查询所有模块", description = "返回 sys_prompt.module 去重列表")
    @GetMapping("/modules")
    public Result<List<String>> modules() {
        List<SysPrompt> prompts = sysPromptMapper.selectList(null);
        List<String> modules = prompts.stream()
                .map(SysPrompt::getModule)
                .filter(m -> m != null && !m.isBlank())
                .distinct()
                .sorted()
                .collect(Collectors.toList());
        return Result.success(modules);
    }

    @Operation(summary = "更新 A/B 测试配置", description = "更新 sys_prompt.is_ab_test 与 ab_test_config 字段")
    @PutMapping("/{id}/ab-test")
    public Result<Void> updateAbTest(@Parameter(description = "提示词ID") @PathVariable Long id,
                                     @RequestBody Map<String, Object> body) {
        SysPrompt prompt = sysPromptMapper.selectById(id);
        if (prompt == null) {
            throw new BusinessException(404, "提示词不存在");
        }
        Object isAbTestVal = body.get("isAbTest");
        if (isAbTestVal != null) {
            prompt.setIsAbTest(isAbTestVal instanceof Number
                    ? ((Number) isAbTestVal).intValue()
                    : Integer.parseInt(String.valueOf(isAbTestVal)));
        }
        Object abTestConfigVal = body.get("abTestConfig");
        if (abTestConfigVal != null) {
            prompt.setAbTestConfig(abTestConfigVal instanceof CharSequence
                    ? abTestConfigVal.toString()
                    : JSONUtil.toJsonStr(abTestConfigVal));
        }
        sysPromptMapper.updateById(prompt);
        return Result.success();
    }

    @Operation(summary = "提示词效果统计", description = "返回调用次数、平均延迟、平均评分")
    @GetMapping("/{id}/stats")
    public Result<Map<String, Object>> stats(@Parameter(description = "提示词ID") @PathVariable Long id) {
        SysPrompt prompt = sysPromptMapper.selectById(id);
        if (prompt == null) {
            throw new BusinessException(404, "提示词不存在");
        }
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("callCount", prompt.getCallCount() != null ? prompt.getCallCount() : 0L);
        result.put("avgLatencyMs", prompt.getAvgLatencyMs() != null ? prompt.getAvgLatencyMs() : 0);
        result.put("avgRating", prompt.getAvgRating() != null ? prompt.getAvgRating() : null);
        return Result.success(result);
    }
}
