package com.marketing.generator.controller.admin;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.marketing.generator.common.Result;
import com.marketing.generator.dto.CaseImportDTO;
import com.marketing.generator.dto.CaseVO;
import com.marketing.generator.service.CaseService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "案例库管理")
@SecurityRequirement(name = "Bearer JWT")
@RestController
@RequestMapping("/api/admin/cases")
public class AdminCaseController {

    private final CaseService caseService;

    public AdminCaseController(CaseService caseService) {
        this.caseService = caseService;
    }

    @Operation(summary = "导入案例", description = "导入案例并调用智谱 embedding 生成向量入库")
    @PostMapping
    public Result<Long> importCase(@RequestBody @Valid CaseImportDTO dto) {
        return Result.success(caseService.importCase(dto));
    }

    @Operation(summary = "分页查询案例", description = "按平台可选过滤分页查询案例库")
    @GetMapping
    public Result<Page<CaseVO>> page(@Parameter(description = "当前页") @RequestParam(defaultValue = "1") long current,
                                     @Parameter(description = "每页大小") @RequestParam(defaultValue = "10") long size,
                                     @Parameter(description = "平台") @RequestParam(required = false) String platform) {
        return Result.success(caseService.page(current, size, platform));
    }

    @Operation(summary = "删除案例", description = "删除案例及其关联向量嵌入")
    @DeleteMapping("/{id}")
    public Result<Void> delete(@Parameter(description = "案例ID") @PathVariable Long id) {
        caseService.delete(id);
        return Result.success();
    }
}
