package com.marketing.generator.controller.user;

import com.marketing.generator.common.BusinessException;
import com.marketing.generator.common.Result;
import com.marketing.generator.common.SecurityUtil;
import com.marketing.generator.dto.InvoiceInfoDTO;
import com.marketing.generator.dto.UsageDailyVO;
import com.marketing.generator.dto.UsageSummaryVO;
import com.marketing.generator.entity.InvoiceInfo;
import com.marketing.generator.entity.Plan;
import com.marketing.generator.service.BillingService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.List;

@Tag(name = "用量账单")
@SecurityRequirement(name = "Bearer JWT")
@RestController
@RequestMapping("/api/user/billing")
public class BillingController {

    private final BillingService billingService;

    public BillingController(BillingService billingService) {
        this.billingService = billingService;
    }

    @Operation(summary = "用量明细", description = "按日查询积分消耗与发布次数，默认最近 30 天")
    @GetMapping("/usage")
    public Result<List<UsageDailyVO>> usage(
            @Parameter(description = "开始日期 yyyy-MM-dd")
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @Parameter(description = "结束日期 yyyy-MM-dd")
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        return Result.success(billingService.usage(requireLogin(), from, to));
    }

    @Operation(summary = "用量汇总", description = "区间内调用次数/积分/成本，以及套餐与预算使用情况")
    @GetMapping("/summary")
    public Result<UsageSummaryVO> summary(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        return Result.success(billingService.summary(requireLogin(), from, to));
    }

    @Operation(summary = "导出用量账单", description = "导出 CSV（UTF-8 BOM），可直接用 Excel 打开")
    @GetMapping("/usage/export")
    public ResponseEntity<byte[]> export(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        String csv = billingService.exportCsv(requireLogin(), from, to);
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=usage.csv")
                .contentType(MediaType.parseMediaType("text/csv;charset=UTF-8"))
                .body(csv.getBytes(StandardCharsets.UTF_8));
    }

    @Operation(summary = "套餐列表")
    @GetMapping("/plans")
    public Result<List<Plan>> plans() {
        return Result.success(billingService.plans());
    }

    @Operation(summary = "发票信息")
    @GetMapping("/invoice")
    public Result<InvoiceInfo> invoice() {
        return Result.success(billingService.invoice(requireLogin()));
    }

    @Operation(summary = "保存发票信息")
    @PutMapping("/invoice")
    public Result<Void> saveInvoice(@RequestBody @Valid InvoiceInfoDTO dto) {
        billingService.saveInvoice(requireLogin(), dto);
        return Result.success();
    }

    @Operation(summary = "设置月度预算", description = "budget 为空表示清除预算")
    @PutMapping("/budget")
    public Result<Void> saveBudget(
            @Parameter(description = "月度预算(元)") @RequestParam(required = false) java.math.BigDecimal budget) {
        billingService.updateUserBudget(requireLogin(), budget);
        return Result.success();
    }

    private Long requireLogin() {
        Long userId = SecurityUtil.currentUserId();
        if (userId == null) {
            throw new BusinessException(401, "未登录");
        }
        return userId;
    }
}
