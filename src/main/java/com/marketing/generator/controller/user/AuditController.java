package com.marketing.generator.controller.user;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.marketing.generator.common.BusinessException;
import com.marketing.generator.common.Result;
import com.marketing.generator.common.SecurityUtil;
import cn.hutool.json.JSONUtil;
import com.marketing.generator.dto.AuditImageRequest;
import com.marketing.generator.dto.GenerateResult;
import com.marketing.generator.dto.AuditRecordPageQuery;
import com.marketing.generator.dto.AuditRecordVO;
import com.marketing.generator.dto.AuditTextRequest;
import com.marketing.generator.service.AuditService;
import com.marketing.generator.service.FeaturePointsService;
import com.marketing.generator.service.GenTaskService;
import com.marketing.generator.service.MembershipBenefitService;
import com.marketing.generator.service.PointsService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springdoc.core.annotations.ParameterObject;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "AI内容审核")
@SecurityRequirement(name = "Bearer JWT")
@RestController
@RequestMapping("/api/audit")
public class AuditController {

    private final AuditService auditService;
    private final FeaturePointsService featurePointsService;
    private final PointsService pointsService;
    private final GenTaskService genTaskService;
    private final MembershipBenefitService membershipBenefitService;

    public AuditController(AuditService auditService,
                           FeaturePointsService featurePointsService,
                           PointsService pointsService,
                           GenTaskService genTaskService,
                           MembershipBenefitService membershipBenefitService) {
        this.auditService = auditService;
        this.featurePointsService = featurePointsService;
        this.pointsService = pointsService;
        this.genTaskService = genTaskService;
        this.membershipBenefitService = membershipBenefitService;
    }

    @Operation(summary = "文本审核", description = "提交文本进行多维度合规审核,返回风险等级/各维度分数/风险词")
    @PostMapping("/text")
    public Result<AuditRecordVO> auditText(@RequestBody @Valid AuditTextRequest request) {
        Long userId = SecurityUtil.currentUserId();
        String featureCode = "audit_text";
        membershipBenefitService.requireFeature(userId, featureCode);
        int cost = featurePointsService.getCost(featureCode);
        int actualCost = 0;
        if (cost > 0) {
            actualCost = pointsService.deductWithActual(userId, cost, null, null, "文本审核", featureCode);
        }
        Long taskId = genTaskService.createTask(userId, "audit", "text_audit", featureCode, "文本审核");
        try {
            AuditRecordVO result = auditService.auditText(request.getText(), userId);
            genTaskService.markSuccess(taskId, GenerateResult.builder()
                    .content(JSONUtil.toJsonStr(result)).build());
            return Result.success(result);
        } catch (RuntimeException e) {
            // 审核失败：按实扣积分退款，并把任务标记为失败终态
            if (actualCost > 0) {
                pointsService.recharge(userId, actualCost, "生成失败退还积分", null, featureCode);
            }
            genTaskService.markFailed(taskId, e.getMessage());
            throw e;
        }
    }

    @Operation(summary = "图像审核", description = "提交图像URL进行多维度合规审核,含 OCR 文本审核")
    @PostMapping("/image")
    public Result<AuditRecordVO> auditImage(@RequestBody @Valid AuditImageRequest request) {
        Long userId = SecurityUtil.currentUserId();
        String featureCode = "audit_image";
        membershipBenefitService.requireFeature(userId, featureCode);
        int cost = featurePointsService.getCost(featureCode);
        int actualCost = 0;
        if (cost > 0) {
            actualCost = pointsService.deductWithActual(userId, cost, null, null, "图像审核", featureCode);
        }
        Long taskId = genTaskService.createTask(userId, "audit", "image_audit", featureCode, "图像审核");
        try {
            AuditRecordVO result = auditService.auditImage(request.getImageUrl(), userId);
            genTaskService.markSuccess(taskId, GenerateResult.builder()
                    .content(JSONUtil.toJsonStr(result)).build());
            return Result.success(result);
        } catch (RuntimeException e) {
            // 审核失败：按实扣积分退款，并把任务标记为失败终态
            if (actualCost > 0) {
                pointsService.recharge(userId, actualCost, "生成失败退还积分", null, featureCode);
            }
            genTaskService.markFailed(taskId, e.getMessage());
            throw e;
        }
    }

    @Operation(summary = "当前用户审核记录列表", description = "分页返回当前用户的审核记录,可按类型/状态/风险等级筛选")
    @GetMapping("/records")
    public Result<Page<AuditRecordVO>> records(@ParameterObject AuditRecordPageQuery query) {
        return Result.success(auditService.getUserRecords(SecurityUtil.currentUserId(), query));
    }

    @Operation(summary = "审核记录详情")
    @GetMapping("/records/{id}")
    public Result<AuditRecordVO> detail(@PathVariable Long id) {
        // 只允许查看本人审核记录，避免通过 ID 越权读取他人数据
        return Result.success(auditService.getRecord(id, SecurityUtil.currentUserId()));
    }
}
