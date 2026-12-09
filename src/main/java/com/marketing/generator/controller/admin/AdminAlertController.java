package com.marketing.generator.controller.admin;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.marketing.generator.common.BusinessException;
import com.marketing.generator.common.Result;
import com.marketing.generator.common.SecurityUtil;
import com.marketing.generator.dto.AlertNotifyConfigDTO;
import com.marketing.generator.entity.SysAdmin;
import com.marketing.generator.entity.SystemAlert;
import com.marketing.generator.mapper.SysAdminMapper;
import com.marketing.generator.mapper.SystemAlertMapper;
import com.marketing.generator.service.AlertDeliveryService;
import com.marketing.generator.service.SysConfigService;
import com.marketing.generator.service.impl.AlertDeliveryServiceImpl;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 系统监控告警
 */
@Tag(name = "管理后台-监控告警")
@SecurityRequirement(name = "Bearer JWT")
@RestController
@RequestMapping("/api/admin/alerts")
public class AdminAlertController {

    private final SystemAlertMapper systemAlertMapper;
    private final SysAdminMapper sysAdminMapper;
    private final SysConfigService sysConfigService;
    private final AlertDeliveryService alertDeliveryService;

    public AdminAlertController(SystemAlertMapper systemAlertMapper, SysAdminMapper sysAdminMapper,
                                SysConfigService sysConfigService,
                                AlertDeliveryService alertDeliveryService) {
        this.systemAlertMapper = systemAlertMapper;
        this.sysAdminMapper = sysAdminMapper;
        this.sysConfigService = sysConfigService;
        this.alertDeliveryService = alertDeliveryService;
    }

    @Operation(summary = "告警通知配置", description = "读取邮件收件人、Webhook 地址与静默窗口")
    @GetMapping("/notification-config")
    public Result<AlertNotifyConfigDTO> getNotificationConfig() {
        AlertNotifyConfigDTO dto = new AlertNotifyConfigDTO();
        dto.setEmailRecipients(sysConfigService.getString(AlertDeliveryServiceImpl.CONFIG_EMAIL_RECIPIENTS, ""));
        dto.setWebhookUrl(sysConfigService.getString(AlertDeliveryServiceImpl.CONFIG_WEBHOOK_URL, ""));
        dto.setSilenceMinutes(sysConfigService.getInt(AlertDeliveryServiceImpl.CONFIG_SILENCE_MINUTES, 0));
        return Result.success(dto);
    }

    @Operation(summary = "保存告警通知配置", description = "保存邮件收件人、Webhook 地址与静默窗口，保存后立即生效")
    @PutMapping("/notification-config")
    public Result<Void> saveNotificationConfig(@RequestBody AlertNotifyConfigDTO dto) {
        if (dto.getSilenceMinutes() != null
                && (dto.getSilenceMinutes() < 0 || dto.getSilenceMinutes() > 1440)) {
            throw new BusinessException(400, "静默窗口需在 0-1440 分钟之间");
        }
        sysConfigService.set(AlertDeliveryServiceImpl.CONFIG_EMAIL_RECIPIENTS,
                dto.getEmailRecipients() == null ? "" : dto.getEmailRecipients().trim());
        sysConfigService.set(AlertDeliveryServiceImpl.CONFIG_WEBHOOK_URL,
                dto.getWebhookUrl() == null ? "" : dto.getWebhookUrl().trim());
        sysConfigService.set(AlertDeliveryServiceImpl.CONFIG_SILENCE_MINUTES,
                String.valueOf(dto.getSilenceMinutes() == null ? 0 : dto.getSilenceMinutes()));
        return Result.success();
    }

    @Operation(summary = "测试告警通知", description = "按当前配置向邮件与 Webhook 各发送一条测试消息，并返回各自结果")
    @PostMapping("/notification-config/test")
    public Result<Map<String, Object>> testNotification() {
        return Result.success(alertDeliveryService.sendTestNotification());
    }

    @Operation(summary = "告警列表", description = "支持 type/level/status 筛选")
    @GetMapping
    public Result<List<SystemAlert>> list(
            @Parameter(description = "告警类型") @RequestParam(required = false) String type,
            @Parameter(description = "告警级别") @RequestParam(required = false) String level,
            @Parameter(description = "状态") @RequestParam(required = false) String status) {
        LambdaQueryWrapper<SystemAlert> wrapper = new LambdaQueryWrapper<>();
        if (type != null && !type.isEmpty()) {
            wrapper.eq(SystemAlert::getType, type);
        }
        if (level != null && !level.isEmpty()) {
            wrapper.eq(SystemAlert::getLevel, level);
        }
        if (status != null && !status.isEmpty()) {
            wrapper.eq(SystemAlert::getStatus, status);
        }
        wrapper.orderByDesc(SystemAlert::getCreateTime);
        List<SystemAlert> list = systemAlertMapper.selectList(wrapper);
        return Result.success(list != null ? list : new ArrayList<>());
    }

    @Operation(summary = "确认告警", description = "将告警状态置为 acknowledged，可附处理备注")
    @PutMapping("/{id}/acknowledge")
    public Result<Void> acknowledge(@Parameter(description = "告警ID") @PathVariable Long id,
                                    @RequestBody(required = false) Map<String, String> body) {
        handle(id, "acknowledged", body == null ? null : body.get("remark"));
        return Result.success();
    }

    @Operation(summary = "解决告警", description = "将告警状态置为 resolved，可附处理备注")
    @PutMapping("/{id}/resolve")
    public Result<Void> resolve(@Parameter(description = "告警ID") @PathVariable Long id,
                                @RequestBody(required = false) Map<String, String> body) {
        handle(id, "resolved", body == null ? null : body.get("remark"));
        return Result.success();
    }

    /**
     * 统一处理告警：记录处理人、备注与处理时间，保证统计可追溯。
     */
    private void handle(Long id, String status, String remark) {
        SystemAlert alert = systemAlertMapper.selectById(id);
        if (alert == null) {
            throw new BusinessException(404, "告警不存在");
        }
        Long adminId = SecurityUtil.currentUserId();
        SysAdmin admin = adminId == null ? null : sysAdminMapper.selectById(adminId);
        SystemAlert update = new SystemAlert();
        update.setId(id);
        update.setStatus(status);
        update.setHandlerId(adminId);
        update.setHandlerName(admin == null ? null
                : (admin.getNickname() != null && !admin.getNickname().isBlank()
                    ? admin.getNickname() : admin.getUsername()));
        update.setHandleRemark(remark);
        if (alert.getHandledAt() == null) {
            update.setHandledAt(LocalDateTime.now());
        }
        update.setUpdateTime(LocalDateTime.now());
        systemAlertMapper.updateById(update);
    }

    @Operation(summary = "告警统计", description = "返回各状态、各级别、各类型数量")
    @GetMapping("/stats")
    public Result<Map<String, Object>> stats() {
        List<SystemAlert> all = systemAlertMapper.selectList(null);
        Map<String, Object> result = new LinkedHashMap<>();

        // 按状态统计
        Map<String, Long> byStatus = new LinkedHashMap<>();
        byStatus.put("active", 0L);
        byStatus.put("acknowledged", 0L);
        byStatus.put("resolved", 0L);
        for (SystemAlert a : all) {
            byStatus.merge(a.getStatus(), 1L, Long::sum);
        }
        result.put("byStatus", byStatus);

        // 按级别统计
        Map<String, Long> byLevel = new LinkedHashMap<>();
        byLevel.put("info", 0L);
        byLevel.put("warning", 0L);
        byLevel.put("critical", 0L);
        for (SystemAlert a : all) {
            byLevel.merge(a.getLevel(), 1L, Long::sum);
        }
        result.put("byLevel", byLevel);

        // 按类型统计
        Map<String, Long> byType = new LinkedHashMap<>();
        for (SystemAlert a : all) {
            byType.merge(a.getType(), 1L, Long::sum);
        }
        result.put("byType", byType);

        long active = byStatus.getOrDefault("active", 0L);
        long acknowledged = byStatus.getOrDefault("acknowledged", 0L);
        result.put("unresolvedCount", active + acknowledged);

        LocalDateTime todayStart = LocalDate.now().atStartOfDay();
        long todayCount = all.stream()
                .filter(a -> a.getCreateTime() != null && !a.getCreateTime().isBefore(todayStart))
                .count();
        result.put("todayCount", todayCount);

        // 平均处理时长（小时，保留一位小数），仅统计已记录处理时间的告警
        double avgHours = all.stream()
                .filter(a -> a.getHandledAt() != null && a.getCreateTime() != null)
                .mapToLong(a -> Math.max(0, Duration.between(a.getCreateTime(), a.getHandledAt()).toMinutes()))
                .average()
                .orElse(0);
        result.put("avgProcessTime", String.format("%.1fh", avgHours / 60.0));

        result.put("total", (long) all.size());
        return Result.success(result);
    }
}
