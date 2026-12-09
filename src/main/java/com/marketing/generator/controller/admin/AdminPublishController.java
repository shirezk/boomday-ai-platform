package com.marketing.generator.controller.admin;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.marketing.generator.common.Result;
import com.marketing.generator.common.SecurityUtil;
import com.marketing.generator.dto.publish.PublishAuditReviewRequest;
import com.marketing.generator.dto.publish.PublishFlowVO;
import com.marketing.generator.service.PublishService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 管理端发布内容复核。
 */
@Tag(name = "管理后台-发布审核")
@SecurityRequirement(name = "Bearer JWT")
@RestController
@RequestMapping("/api/admin/publish")
public class AdminPublishController {

    private final PublishService publishService;

    public AdminPublishController(PublishService publishService) {
        this.publishService = publishService;
    }

    @Operation(summary = "待复核发布列表", description = "按审核状态分页查询发布流，默认 pending")
    @GetMapping("/audit-queue")
    public Result<Page<PublishFlowVO>> auditQueue(
            @Parameter(description = "审核状态: pending/passed/rejected") @RequestParam(required = false) String auditStatus,
            @Parameter(description = "页码") @RequestParam(defaultValue = "1") int page,
            @Parameter(description = "每页数量") @RequestParam(defaultValue = "10") int size) {
        return Result.success(publishService.pageAuditQueue(auditStatus, page, size));
    }

    @Operation(summary = "复核发布内容", description = "passed 允许发布；rejected 禁止发布")
    @PostMapping("/{id}/audit")
    public Result<Void> audit(@Parameter(description = "发布流ID") @PathVariable Long id,
                              @RequestBody @Valid PublishAuditReviewRequest request) {
        publishService.reviewAudit(id, request.getResult(), request.getRemark(), SecurityUtil.currentUserId());
        return Result.success();
    }
}
