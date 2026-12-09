package com.marketing.generator.controller.admin;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.marketing.generator.common.Result;
import com.marketing.generator.common.SecurityUtil;
import com.marketing.generator.dto.AuditBatchReviewRequest;
import com.marketing.generator.dto.AuditRecordPageQuery;
import com.marketing.generator.dto.AuditRecordVO;
import com.marketing.generator.dto.AuditReviewAction;
import com.marketing.generator.dto.AuditAppealHandleRequest;
import com.marketing.generator.dto.AuditAppealPageQuery;
import com.marketing.generator.dto.AuditAppealVO;
import com.marketing.generator.dto.AuditRuleUpdateDTO;
import com.marketing.generator.entity.AuditRule;
import com.marketing.generator.service.AuditAppealService;
import com.marketing.generator.service.AuditRuleService;
import com.marketing.generator.service.AuditService;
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

@Tag(name = "管理后台-内容审核")
@SecurityRequirement(name = "Bearer JWT")
@RestController
@RequestMapping("/api/admin/audit")
public class AdminAuditController {

    private final AuditService auditService;
    private final AuditRuleService auditRuleService;
    private final AuditAppealService appealService;

    public AdminAuditController(AuditService auditService,
                                AuditRuleService auditRuleService,
                                AuditAppealService appealService) {
        this.auditService = auditService;
        this.auditRuleService = auditRuleService;
        this.appealService = appealService;
    }

    @Operation(summary = "复核队列分页", description = "按状态/类型/风险等级/日期范围可选过滤分页查询审核记录")
    @GetMapping("/records")
    public Result<Page<AuditRecordVO>> records(@ParameterObject AuditRecordPageQuery query) {
        return Result.success(auditService.getReviewQueue(query));
    }

    @Operation(summary = "记录详情")
    @GetMapping("/records/{id}")
    public Result<AuditRecordVO> detail(@Parameter(description = "记录ID") @PathVariable Long id) {
        return Result.success(auditService.getRecord(id));
    }

    @Operation(summary = "复核操作", description = "对单条审核记录进行复核: review_passed/review_violated/false_alarm")
    @PostMapping("/records/{id}/review")
    public Result<Void> review(@Parameter(description = "记录ID") @PathVariable Long id,
                                @RequestBody @Valid AuditReviewAction action) {
        auditService.review(id, action.getResult(), action.getRemark(), SecurityUtil.currentUserId());
        return Result.success();
    }

    @Operation(summary = "批量复核", description = "对多条审核记录进行批量复核,支持统一填写备注")
    @PostMapping("/records/batch-review")
    public Result<Void> batchReview(@RequestBody @Valid AuditBatchReviewRequest request) {
        auditService.batchReview(request.getIds(), request.getResult(), request.getRemark(),
                SecurityUtil.currentUserId());
        return Result.success();
    }

    @Operation(summary = "审核规则列表", description = "按审核类型可选过滤规则列表")
    @GetMapping("/rules")
    public Result<List<AuditRule>> rules(@Parameter(description = "审核类型(可选): text/image")
                                          @RequestParam(required = false) String auditType) {
        return Result.success(auditRuleService.getRules(auditType));
    }

    @Operation(summary = "新增审核规则", description = "新增一条审核规则,保存后实时生效")
    @PostMapping("/rules")
    public Result<AuditRule> createRule(@RequestBody @Valid AuditRuleUpdateDTO dto) {
        return Result.success(auditRuleService.createRule(dto));
    }

    @Operation(summary = "更新审核规则", description = "更新规则的阈值/处置策略/启用状态,变更实时生效")
    @PutMapping("/rules/{id}")
    public Result<Void> updateRule(@Parameter(description = "规则ID") @PathVariable Long id,
                                    @RequestBody @Valid AuditRuleUpdateDTO dto) {
        auditRuleService.updateRule(id, dto);
        return Result.success();
    }

    @Operation(summary = "启用/禁用审核规则")
    @PatchMapping("/rules/{id}/enabled")
    public Result<Void> toggleRule(@PathVariable Long id,
                                   @Parameter(description = "启用状态: 1启用 0禁用") @RequestParam Integer enabled) {
        auditRuleService.toggleRule(id, enabled);
        return Result.success();
    }

    @Operation(summary = "删除审核规则")
    @DeleteMapping("/rules/{id}")
    public Result<Void> deleteRule(@PathVariable Long id) {
        auditRuleService.deleteRule(id);
        return Result.success();
    }

    @Operation(summary = "申诉单分页", description = "按状态可选过滤分页查询审核申诉，并带出原审核内容与处理时限")
    @GetMapping("/appeals")
    public Result<Page<AuditAppealVO>> appeals(@ParameterObject AuditAppealPageQuery query) {
        return Result.success(appealService.adminPage(query));
    }

    @Operation(summary = "处理申诉", description = "approve=true 标记误杀并通知用户, false 驳回并通知用户")
    @PostMapping("/appeals/{id}/handle")
    public Result<Void> handleAppeal(@PathVariable Long id,
                                     @RequestBody @Valid AuditAppealHandleRequest request) {
        appealService.handle(id, request.getApprove(), request.getNote(), SecurityUtil.currentUserId());
        return Result.success();
    }
}
