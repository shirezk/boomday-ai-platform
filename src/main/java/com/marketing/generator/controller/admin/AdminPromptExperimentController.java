package com.marketing.generator.controller.admin;

import com.marketing.generator.common.Result;
import com.marketing.generator.dto.PromptExperimentDTO;
import com.marketing.generator.entity.PromptExperiment;
import com.marketing.generator.entity.PromptVariant;
import com.marketing.generator.service.PromptExperimentService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

/**
 * 管理端 Prompt A/B 实验配置与样本量看板。
 */
@Tag(name = "管理后台-Prompt实验")
@SecurityRequirement(name = "Bearer JWT")
@RestController
@RequestMapping("/api/admin/prompt-experiments")
public class AdminPromptExperimentController {

    private final PromptExperimentService promptExperimentService;

    public AdminPromptExperimentController(PromptExperimentService promptExperimentService) {
        this.promptExperimentService = promptExperimentService;
    }

    @Operation(summary = "实验列表")
    @GetMapping
    public Result<List<PromptExperiment>> list(
            @Parameter(description = "提示词编码") @RequestParam(required = false) String promptCode) {
        return Result.success(promptExperimentService.list(promptCode));
    }

    @Operation(summary = "实验变体")
    @GetMapping("/{id}/variants")
    public Result<List<PromptVariant>> variants(@PathVariable Long id) {
        return Result.success(promptExperimentService.variants(id));
    }

    @Operation(summary = "创建实验")
    @PostMapping
    public Result<PromptExperiment> create(@RequestBody @Valid PromptExperimentDTO dto) {
        return Result.success(promptExperimentService.create(dto));
    }

    @Operation(summary = "启停实验")
    @PutMapping("/{id}/status")
    public Result<Void> updateStatus(@PathVariable Long id, @RequestParam String status) {
        promptExperimentService.updateStatus(id, status);
        return Result.success();
    }

    @Operation(summary = "实验曝光样本量")
    @GetMapping("/{id}/stats")
    public Result<Map<String, Long>> stats(@PathVariable Long id) {
        return Result.success(promptExperimentService.exposureStats(id));
    }
}
