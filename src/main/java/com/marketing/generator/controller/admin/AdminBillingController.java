package com.marketing.generator.controller.admin;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.marketing.generator.common.Result;
import com.marketing.generator.dto.UsageDailyVO;
import com.marketing.generator.service.BillingService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.math.BigDecimal;
import java.time.LocalDate;

@Tag(name = "用量账单管理")
@SecurityRequirement(name = "Bearer JWT")
@RestController
@RequestMapping("/api/admin/billing")
public class AdminBillingController {

    private final BillingService billingService;

    public AdminBillingController(BillingService billingService) {
        this.billingService = billingService;
    }

    @Operation(summary = "设置工作空间月度预算", description = "传空值表示取消预算告警")
    @PutMapping("/workspaces/{id}/budget")
    public Result<Void> updateBudget(@Parameter(description = "工作空间ID") @PathVariable Long id,
                                     @Parameter(description = "月度预算(元)") @RequestParam(required = false) BigDecimal budget) {
        billingService.updateBudget(id, budget);
        return Result.success();
    }

    @Operation(summary = "B13 管理端用量明细分页", description = "按工作空间 / 日期范围分页查询 usage_daily，workspaceId 为空查全部")
    @GetMapping("/usage")
    public Result<Page<UsageDailyVO>> adminUsage(
            @Parameter(description = "工作空间ID(可选)") @RequestParam(required = false) Long workspaceId,
            @Parameter(description = "起始日期 yyyy-MM-dd(可选, 默认近30天)")
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @Parameter(description = "结束日期 yyyy-MM-dd(可选)")
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @Parameter(description = "页码, 从1开始") @RequestParam(defaultValue = "1") long current,
            @Parameter(description = "每页条数") @RequestParam(defaultValue = "10") long size) {
        return Result.success(billingService.adminUsage(workspaceId, from, to, current, size));
    }
}
