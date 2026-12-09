package com.marketing.generator.controller.admin;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.marketing.generator.common.BusinessException;
import com.marketing.generator.common.Result;
import com.marketing.generator.common.SecurityUtil;
import com.marketing.generator.entity.HelpTicket;
import com.marketing.generator.entity.SysAdmin;
import com.marketing.generator.mapper.HelpTicketMapper;
import com.marketing.generator.mapper.SysAdminMapper;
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
 * 管理后台-工单管理：帮助中心工单的受理与回复。
 */
@Tag(name = "管理后台-工单管理")
@SecurityRequirement(name = "Bearer JWT")
@RestController
@RequestMapping("/api/admin/tickets")
public class AdminTicketController {

    private final HelpTicketMapper helpTicketMapper;
    private final SysAdminMapper sysAdminMapper;
    private final NotificationService notificationService;

    public AdminTicketController(HelpTicketMapper helpTicketMapper, SysAdminMapper sysAdminMapper,
                                 NotificationService notificationService) {
        this.helpTicketMapper = helpTicketMapper;
        this.sysAdminMapper = sysAdminMapper;
        this.notificationService = notificationService;
    }

    @Operation(summary = "工单列表", description = "支持状态与关键字（标题/描述/联系方式）筛选")
    @GetMapping
    public Result<Page<HelpTicket>> list(
            @Parameter(description = "页码") @RequestParam(defaultValue = "1") long page,
            @Parameter(description = "每页数量") @RequestParam(defaultValue = "10") long size,
            @Parameter(description = "状态 pending/processing/resolved") @RequestParam(required = false) String status,
            @Parameter(description = "关键字") @RequestParam(required = false) String keyword) {
        LambdaQueryWrapper<HelpTicket> wrapper = new LambdaQueryWrapper<>();
        if (status != null && !status.isBlank()) {
            wrapper.eq(HelpTicket::getStatus, status);
        }
        if (keyword != null && !keyword.isBlank()) {
            String value = keyword.trim();
            wrapper.and(w -> w.like(HelpTicket::getTitle, value)
                    .or().like(HelpTicket::getDescription, value)
                    .or().like(HelpTicket::getContact, value));
        }
        wrapper.orderByDesc(HelpTicket::getId);
        return Result.success(helpTicketMapper.selectPage(new Page<>(page, size), wrapper));
    }

    @Operation(summary = "工单统计", description = "按状态统计工单数量")
    @GetMapping("/stats")
    public Result<Map<String, Object>> stats() {
        Map<String, Object> result = new LinkedHashMap<>();
        long pending = countByStatus("pending");
        long processing = countByStatus("processing");
        long resolved = countByStatus("resolved");
        result.put("pending", pending);
        result.put("processing", processing);
        result.put("resolved", resolved);
        result.put("total", pending + processing + resolved);
        return Result.success(result);
    }

    @Operation(summary = "受理/回复工单", description = "body: status(processing/resolved), reply(处理回复)")
    @PutMapping("/{id}/handle")
    public Result<Void> handle(@Parameter(description = "工单ID") @PathVariable Long id,
                               @RequestBody Map<String, String> body) {
        HelpTicket ticket = helpTicketMapper.selectById(id);
        if (ticket == null) {
            throw new BusinessException(404, "工单不存在");
        }
        String status = body == null ? null : body.get("status");
        String reply = body == null ? null : body.get("reply");
        if (status == null || status.isBlank()) {
            throw new BusinessException(400, "请选择工单状态");
        }
        if (!"processing".equals(status) && !"resolved".equals(status)) {
            throw new BusinessException(400, "工单状态仅支持 processing/resolved");
        }
        if ("resolved".equals(status) && (reply == null || reply.isBlank())) {
            throw new BusinessException(400, "解决工单时请填写处理回复");
        }

        Long adminId = SecurityUtil.currentUserId();
        SysAdmin admin = adminId == null ? null : sysAdminMapper.selectById(adminId);
        ticket.setStatus(status);
        if (reply != null && !reply.isBlank()) {
            ticket.setReply(reply);
        }
        ticket.setHandlerId(adminId);
        ticket.setHandlerName(admin == null ? null
                : (admin.getNickname() != null && !admin.getNickname().isBlank()
                    ? admin.getNickname() : admin.getUsername()));
        ticket.setHandledAt(LocalDateTime.now());
        ticket.setUpdatedAt(LocalDateTime.now());
        helpTicketMapper.updateById(ticket);
        if ("resolved".equals(status) && ticket.getUserId() != null) {
            try {
                notificationService.notifyWithBiz(ticket.getUserId(), "support", "工单已处理",
                        "您提交的工单《" + ticket.getTitle() + "》已解决：" + ticket.getReply(),
                        "ticket", ticket.getId(), true);
            } catch (Exception ignored) {
                // 通知失败不影响工单处理结果
            }
        }
        return Result.success();
    }

    private long countByStatus(String status) {
        Long count = helpTicketMapper.selectCount(new LambdaQueryWrapper<HelpTicket>()
                .eq(HelpTicket::getStatus, status));
        return count == null ? 0L : count;
    }
}
