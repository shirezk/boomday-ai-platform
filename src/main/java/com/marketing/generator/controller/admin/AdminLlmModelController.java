package com.marketing.generator.controller.admin;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.marketing.generator.common.Result;
import com.marketing.generator.dto.LlmModelCreateDTO;
import com.marketing.generator.dto.LlmModelPageQuery;
import com.marketing.generator.dto.LlmModelUpdateDTO;
import com.marketing.generator.dto.LlmModelVO;
import com.marketing.generator.service.HealthCheckService;
import com.marketing.generator.service.LlmModelService;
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

import java.util.List;
import java.util.Map;

@Tag(name = "LLM大模型配置管理")
@SecurityRequirement(name = "Bearer JWT")
@RestController
@RequestMapping("/api/admin/llm-models")
public class AdminLlmModelController {

    private final LlmModelService llmModelService;
    private final HealthCheckService healthCheckService;

    public AdminLlmModelController(LlmModelService llmModelService,
                                    HealthCheckService healthCheckService) {
        this.llmModelService = llmModelService;
        this.healthCheckService = healthCheckService;
    }

    @Operation(summary = "创建LLM大模型配置")
    @PostMapping
    public Result<Long> create(@RequestBody @Valid LlmModelCreateDTO dto) {
        return Result.success(llmModelService.create(dto));
    }

    @Operation(summary = "更新LLM大模型配置")
    @PutMapping("/{id}")
    public Result<Void> update(@Parameter(description = "模型ID") @PathVariable Long id,
                               @RequestBody @Valid LlmModelUpdateDTO dto) {
        llmModelService.update(id, dto);
        return Result.success();
    }

    @Operation(summary = "分页查询LLM大模型配置")
    @GetMapping
    public Result<Page<LlmModelVO>> page(@ParameterObject LlmModelPageQuery query) {
        return Result.success(llmModelService.page(query));
    }

    @Operation(summary = "删除LLM大模型配置")
    @DeleteMapping("/{id}")
    public Result<Void> delete(@Parameter(description = "模型ID") @PathVariable Long id) {
        llmModelService.delete(id);
        return Result.success();
    }

    @Operation(summary = "更新LLM大模型状态", description = "启用/禁用: 1启用 0禁用")
    @PatchMapping("/{id}/status")
    public Result<Void> updateStatus(@Parameter(description = "模型ID") @PathVariable Long id,
                                     @Parameter(description = "状态: 1启用 0禁用") @RequestParam Integer enabled) {
        llmModelService.updateStatus(id, enabled);
        return Result.success();
    }

    @Operation(summary = "手动执行模型健康探活",
            description = "立即对所有已启用模型(或指定 modelId)发送探活请求, 更新 last_health_time 与 last_health_status 字段")
    @PostMapping("/health-check")
    public Result<Object> healthCheck(
            @Parameter(description = "可选: 指定模型ID, 仅探活该模型; 不传则全量探活")
            @RequestParam(required = false) Long modelId) {
        if (modelId != null) {
            return Result.success(healthCheckService.checkModel(modelId));
        }
        List<Map<String, Object>> results = healthCheckService.checkAllModels();
        return Result.success(results);
    }
}
