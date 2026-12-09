package com.marketing.generator.service;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.marketing.generator.dto.NotificationPageQuery;
import com.marketing.generator.dto.NotificationPreferenceVO;
import com.marketing.generator.dto.UserNotificationVO;

import java.util.List;

public interface NotificationService {

    /**
     * 写入一条站内通知；sendEmail=true 时若用户有邮箱则同步发送通知邮件（失败不影响落库）。
     */
    void notify(Long userId, String type, String title, String content, boolean sendEmail);

    default void notify(Long userId, String type, String title, String content) {
        notify(userId, type, title, content, true);
    }

    /**
     * 写入带业务关联的站内通知，便于前端从消息中心跳转到对应业务页面。
     * sendEmail 为 false 时只写站内信，适用于批量任务完成提醒。
     */
    void notifyWithBiz(Long userId, String type, String title, String content,
                       String bizType, Long bizId, boolean sendEmail);

    default void notifyWithBiz(Long userId, String type, String title, String content,
                               String bizType, Long bizId) {
        notifyWithBiz(userId, type, title, content, bizType, bizId, true);
    }

    Page<UserNotificationVO> pageMy(NotificationPageQuery query, Long userId);

    void markRead(Long id, Long userId);

    void markAllRead(Long userId);

    long countUnread(Long userId);

    /**
     * 查询用户通知偏好；数据库无记录的事件类型返回默认开启。
     */
    List<NotificationPreferenceVO> listPreferences(Long userId);

    /**
     * 保存（upsert）用户通知偏好。
     */
    void savePreferences(Long userId, List<NotificationPreferenceVO> preferences);
}
