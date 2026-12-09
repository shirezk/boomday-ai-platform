package com.marketing.generator.controller.user;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.marketing.generator.common.Result;
import com.marketing.generator.common.SecurityUtil;
import com.marketing.generator.dto.NotificationPageQuery;
import com.marketing.generator.dto.NotificationPreferenceVO;
import com.marketing.generator.dto.UserNotificationVO;
import com.marketing.generator.service.NotificationService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springdoc.core.annotations.ParameterObject;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@Tag(name = "用户通知中心")
@SecurityRequirement(name = "Bearer JWT")
@RestController
@RequestMapping("/api/user/notifications")
public class NotificationController {

    private final NotificationService notificationService;

    public NotificationController(NotificationService notificationService) {
        this.notificationService = notificationService;
    }

    @Operation(summary = "分页查询我的站内通知")
    @GetMapping
    public Result<Page<UserNotificationVO>> page(@ParameterObject NotificationPageQuery query) {
        return Result.success(notificationService.pageMy(query, SecurityUtil.currentUserId()));
    }

    @Operation(summary = "查询未读通知数量")
    @GetMapping("/unread-count")
    public Result<Long> unreadCount() {
        return Result.success(notificationService.countUnread(SecurityUtil.currentUserId()));
    }

    @Operation(summary = "标记单条通知为已读")
    @PutMapping("/{id}/read")
    public Result<Void> markRead(@PathVariable Long id) {
        notificationService.markRead(id, SecurityUtil.currentUserId());
        return Result.success(null);
    }

    @Operation(summary = "全部标记为已读")
    @PutMapping("/read-all")
    public Result<Void> markAllRead() {
        notificationService.markAllRead(SecurityUtil.currentUserId());
        return Result.success(null);
    }

    @Operation(summary = "查询通知偏好", description = "未配置的事件类型返回默认开启")
    @GetMapping("/preferences")
    public Result<List<NotificationPreferenceVO>> preferences() {
        return Result.success(notificationService.listPreferences(SecurityUtil.currentUserId()));
    }

    @Operation(summary = "保存通知偏好", description = "请求体为偏好列表，按 eventType upsert")
    @PutMapping("/preferences")
    public Result<Void> savePreferences(@RequestBody List<NotificationPreferenceVO> preferences) {
        notificationService.savePreferences(SecurityUtil.currentUserId(), preferences);
        return Result.success(null);
    }
}
