package com.marketing.generator.controller.admin;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.marketing.generator.common.BusinessException;
import com.marketing.generator.common.Result;
import com.marketing.generator.common.SecurityUtil;
import com.marketing.generator.entity.InvoiceRequest;
import com.marketing.generator.mapper.InvoiceRequestMapper;
import com.marketing.generator.service.NotificationService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 管理后台-发票管理：发票申请的开票与驳回流转。
 */
@Tag(name = "管理后台-发票管理")
@SecurityRequirement(name = "Bearer JWT")
@RestController
@RequestMapping("/api/admin/invoices")
public class AdminInvoiceController {

    private final InvoiceRequestMapper invoiceRequestMapper;
    private final NotificationService notificationService;

    public AdminInvoiceController(InvoiceRequestMapper invoiceRequestMapper,
                                  NotificationService notificationService) {
        this.invoiceRequestMapper = invoiceRequestMapper;
        this.notificationService = notificationService;
    }

    @Operation(summary = "发票申请列表", description = "支持状态与关键字（抬头/税号/邮箱）筛选")
    @GetMapping
    public Result<Page<InvoiceRequest>> list(
            @Parameter(description = "页码") @RequestParam(defaultValue = "1") long page,
            @Parameter(description = "每页数量") @RequestParam(defaultValue = "10") long size,
            @Parameter(description = "状态 pending/issued/rejected") @RequestParam(required = false) String status,
            @Parameter(description = "关键字") @RequestParam(required = false) String keyword) {
        LambdaQueryWrapper<InvoiceRequest> wrapper = new LambdaQueryWrapper<>();
        if (status != null && !status.isBlank()) {
            wrapper.eq(InvoiceRequest::getStatus, status);
        }
        if (keyword != null && !keyword.isBlank()) {
            String value = keyword.trim();
            wrapper.and(w -> w.like(InvoiceRequest::getTitle, value)
                    .or().like(InvoiceRequest::getTaxNo, value)
                    .or().like(InvoiceRequest::getEmail, value)
                    .or().like(InvoiceRequest::getInvoiceNo, value));
        }
        wrapper.orderByDesc(InvoiceRequest::getId);
        return Result.success(invoiceRequestMapper.selectPage(new Page<>(page, size), wrapper));
    }

    @Operation(summary = "发票统计", description = "按状态统计发票申请数量与金额")
    @GetMapping("/stats")
    public Result<Map<String, Object>> stats() {
        Map<String, Object> result = new LinkedHashMap<>();
        long pending = countByStatus("pending");
        long issued = countByStatus("issued");
        long rejected = countByStatus("rejected");
        result.put("pending", pending);
        result.put("issued", issued);
        result.put("rejected", rejected);
        result.put("total", pending + issued + rejected);
        return Result.success(result);
    }

    @Operation(summary = "开票", description = "填写发票号与文件地址，状态置为 issued")
    @PutMapping("/{id}/issue")
    public Result<Void> issue(@Parameter(description = "申请ID") @PathVariable Long id,
                              @RequestBody Map<String, String> body) {
        InvoiceRequest request = requirePending(id);
        String invoiceNo = body == null ? null : body.get("invoiceNo");
        String fileUrl = body == null ? null : body.get("fileUrl");
        if ((invoiceNo == null || invoiceNo.isBlank()) && (fileUrl == null || fileUrl.isBlank())) {
            throw new BusinessException(400, "请填写发票号或发票文件地址");
        }
        request.setStatus("issued");
        request.setInvoiceNo(invoiceNo);
        request.setFileUrl(fileUrl);
        request.setRejectReason(null);
        request.setHandledBy(SecurityUtil.currentUserId());
        request.setHandledAt(LocalDateTime.now());
        request.setUpdatedAt(LocalDateTime.now());
        invoiceRequestMapper.updateById(request);
        notifyUser(request.getUserId(), "发票已开具",
                "您的发票申请已处理，发票号：" + (invoiceNo == null || invoiceNo.isBlank() ? "见附件" : invoiceNo),
                request.getId());
        return Result.success();
    }

    @Operation(summary = "驳回发票申请", description = "填写驳回原因，状态置为 rejected")
    @PutMapping("/{id}/reject")
    public Result<Void> reject(@Parameter(description = "申请ID") @PathVariable Long id,
                               @RequestBody Map<String, String> body) {
        InvoiceRequest request = requirePending(id);
        String reason = body == null ? null : body.get("rejectReason");
        if (reason == null || reason.isBlank()) {
            throw new BusinessException(400, "请填写驳回原因");
        }
        request.setStatus("rejected");
        request.setRejectReason(reason);
        request.setHandledBy(SecurityUtil.currentUserId());
        request.setHandledAt(LocalDateTime.now());
        request.setUpdatedAt(LocalDateTime.now());
        invoiceRequestMapper.updateById(request);
        notifyUser(request.getUserId(), "发票申请已驳回", "驳回原因：" + reason, request.getId());
        return Result.success();
    }

    private void notifyUser(Long userId, String title, String content, Long invoiceId) {
        if (userId == null) {
            return;
        }
        try {
            notificationService.notifyWithBiz(userId, "finance", title, content, "invoice", invoiceId, true);
        } catch (Exception ignored) {
            // 通知失败不影响开票/驳回结果
        }
    }

    private InvoiceRequest requirePending(Long id) {
        InvoiceRequest request = invoiceRequestMapper.selectById(id);
        if (request == null) {
            throw new BusinessException(404, "发票申请不存在");
        }
        if (!"pending".equals(request.getStatus())) {
            throw new BusinessException(400, "该申请已处理，不能重复操作");
        }
        return request;
    }

    private long countByStatus(String status) {
        Long count = invoiceRequestMapper.selectCount(new LambdaQueryWrapper<InvoiceRequest>()
                .eq(InvoiceRequest::getStatus, status));
        return count == null ? 0L : count;
    }
}
