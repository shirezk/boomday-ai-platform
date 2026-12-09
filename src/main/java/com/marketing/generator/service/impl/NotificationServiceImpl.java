package com.marketing.generator.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.marketing.generator.common.BusinessException;
import com.marketing.generator.dto.NotificationPageQuery;
import com.marketing.generator.dto.NotificationPreferenceVO;
import com.marketing.generator.dto.UserNotificationVO;
import com.marketing.generator.entity.SysUser;
import com.marketing.generator.entity.UserNotification;
import com.marketing.generator.entity.UserNotificationPreference;
import com.marketing.generator.mapper.SysUserMapper;
import com.marketing.generator.mapper.UserNotificationMapper;
import com.marketing.generator.mapper.UserNotificationPreferenceMapper;
import com.marketing.generator.service.MailService;
import com.marketing.generator.service.NotificationService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

@Service
public class NotificationServiceImpl implements NotificationService {

    private static final Logger log = LoggerFactory.getLogger(NotificationServiceImpl.class);

    /** 未配置偏好时默认展示的常见事件类型 */
    private static final List<String> DEFAULT_EVENT_TYPES = List.of(
            "task", "generate", "audit", "refund", "publish", "subscription", "budget", "points", "workflow");

    private final UserNotificationMapper notificationMapper;
    private final SysUserMapper sysUserMapper;
    private final MailService mailService;
    private final UserNotificationPreferenceMapper preferenceMapper;

    public NotificationServiceImpl(UserNotificationMapper notificationMapper,
                                   SysUserMapper sysUserMapper,
                                   MailService mailService,
                                   UserNotificationPreferenceMapper preferenceMapper) {
        this.notificationMapper = notificationMapper;
        this.sysUserMapper = sysUserMapper;
        this.mailService = mailService;
        this.preferenceMapper = preferenceMapper;
    }

    @Override
    public void notify(Long userId, String type, String title, String content, boolean sendEmail) {
        insert(userId, type, title, content, null, null, sendEmail);
    }

    @Override
    public void notifyWithBiz(Long userId, String type, String title, String content, String bizType, Long bizId) {
        notifyWithBiz(userId, type, title, content, bizType, bizId, true);
    }

    @Override
    public void notifyWithBiz(Long userId, String type, String title, String content,
                              String bizType, Long bizId, boolean sendEmail) {
        insert(userId, type, title, content, bizType, bizId, sendEmail);
    }

    private void insert(Long userId, String type, String title, String content,
                        String bizType, Long bizId, boolean sendEmail) {
        if (userId == null) {
            return;
        }
        String eventType = StringUtils.hasText(type) ? type : "system";
        // 用户存在该事件类型偏好时：关闭站内信则不落库，关闭邮件则不发邮件
        UserNotificationPreference preference = findPreference(userId, eventType);
        if (preference != null) {
            if (preference.getInAppEnabled() != null && preference.getInAppEnabled() == 0) {
                return;
            }
            if (preference.getEmailEnabled() != null && preference.getEmailEnabled() == 0) {
                sendEmail = false;
            }
        }
        UserNotification entity = new UserNotification();
        entity.setUserId(userId);
        entity.setType(eventType);
        entity.setBizType(bizType);
        entity.setBizId(bizId);
        entity.setTitle(title == null ? "" : title);
        entity.setContent(content == null ? "" : content);
        entity.setIsRead(0);
        notificationMapper.insert(entity);

        if (sendEmail) {
            try {
                SysUser user = sysUserMapper.selectById(userId);
                if (user != null && StringUtils.hasText(user.getEmail())) {
                    mailService.sendNotificationEmail(user.getEmail(), entity.getTitle(), entity.getContent());
                }
            } catch (Exception e) {
                // 邮件失败不影响站内信落库
                log.warn("通知邮件发送异常(已忽略), userId={}, title={}", userId, title, e);
            }
        }
    }

    @Override
    public Page<UserNotificationVO> pageMy(NotificationPageQuery query, Long userId) {
        long pageNum = query != null && query.getPageNum() != null && query.getPageNum() > 0 ? query.getPageNum() : 1;
        long pageSize = query != null && query.getPageSize() != null && query.getPageSize() > 0 ? query.getPageSize() : 20;
        Page<UserNotification> page = new Page<>(pageNum, pageSize);
        LambdaQueryWrapper<UserNotification> wrapper = new LambdaQueryWrapper<UserNotification>()
                .eq(UserNotification::getUserId, userId)
                .orderByDesc(UserNotification::getCreatedAt);
        if (query != null && StringUtils.hasText(query.getType())) {
            wrapper.eq(UserNotification::getType, query.getType());
        }
        if (query != null && query.getIsRead() != null) {
            wrapper.eq(UserNotification::getIsRead, query.getIsRead());
        }
        Page<UserNotification> result = notificationMapper.selectPage(page, wrapper);
        List<UserNotificationVO> vos = result.getRecords().stream()
                .map(UserNotificationVO::from)
                .toList();
        Page<UserNotificationVO> voPage = new Page<>(result.getCurrent(), result.getSize(), result.getTotal());
        voPage.setRecords(vos);
        return voPage;
    }

    @Override
    public void markRead(Long id, Long userId) {
        UserNotification entity = notificationMapper.selectById(id);
        if (entity == null) {
            throw new BusinessException(404, "通知不存在");
        }
        if (userId == null || !userId.equals(entity.getUserId())) {
            throw new BusinessException(403, "无权操作该通知");
        }
        if (entity.getIsRead() != null && entity.getIsRead() == 1) {
            return;
        }
        entity.setIsRead(1);
        notificationMapper.updateById(entity);
    }

    @Override
    public void markAllRead(Long userId) {
        LambdaUpdateWrapper<UserNotification> wrapper = new LambdaUpdateWrapper<UserNotification>()
                .eq(UserNotification::getUserId, userId)
                .eq(UserNotification::getIsRead, 0)
                .set(UserNotification::getIsRead, 1);
        notificationMapper.update(null, wrapper);
    }

    @Override
    public long countUnread(Long userId) {
        LambdaQueryWrapper<UserNotification> wrapper = new LambdaQueryWrapper<UserNotification>()
                .eq(UserNotification::getUserId, userId)
                .eq(UserNotification::getIsRead, 0);
        Long count = notificationMapper.selectCount(wrapper);
        return count == null ? 0L : count;
    }

    @Override
    public List<NotificationPreferenceVO> listPreferences(Long userId) {
        Map<String, UserNotificationPreference> stored = new LinkedHashMap<>();
        if (userId != null) {
            List<UserNotificationPreference> rows = preferenceMapper.selectList(
                    new LambdaQueryWrapper<UserNotificationPreference>()
                            .eq(UserNotificationPreference::getUserId, userId));
            if (rows != null) {
                for (UserNotificationPreference row : rows) {
                    if (row != null && StringUtils.hasText(row.getEventType())) {
                        stored.put(row.getEventType(), row);
                    }
                }
            }
        }
        List<NotificationPreferenceVO> result = new ArrayList<>();
        Set<String> seen = new LinkedHashSet<>();
        for (String eventType : DEFAULT_EVENT_TYPES) {
            result.add(toPreferenceVO(eventType, stored.get(eventType)));
            seen.add(eventType);
        }
        for (UserNotificationPreference row : stored.values()) {
            if (!seen.contains(row.getEventType())) {
                result.add(toPreferenceVO(row.getEventType(), row));
            }
        }
        return result;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void savePreferences(Long userId, List<NotificationPreferenceVO> preferences) {
        if (userId == null || preferences == null || preferences.isEmpty()) {
            return;
        }
        for (NotificationPreferenceVO preference : preferences) {
            if (preference == null || !StringUtils.hasText(preference.getEventType())) {
                continue;
            }
            String eventType = preference.getEventType().trim();
            int inApp = preference.getInAppEnabled() != null && preference.getInAppEnabled() == 0 ? 0 : 1;
            int email = preference.getEmailEnabled() != null && preference.getEmailEnabled() == 0 ? 0 : 1;
            UserNotificationPreference existing = findPreference(userId, eventType);
            if (existing == null) {
                UserNotificationPreference entity = new UserNotificationPreference();
                entity.setUserId(userId);
                entity.setEventType(eventType);
                entity.setInAppEnabled(inApp);
                entity.setEmailEnabled(email);
                try {
                    preferenceMapper.insert(entity);
                } catch (DuplicateKeyException e) {
                    UserNotificationPreference concurrent = findPreference(userId, eventType);
                    if (concurrent == null) {
                        throw e;
                    }
                    concurrent.setInAppEnabled(inApp);
                    concurrent.setEmailEnabled(email);
                    preferenceMapper.updateById(concurrent);
                }
            } else {
                existing.setInAppEnabled(inApp);
                existing.setEmailEnabled(email);
                preferenceMapper.updateById(existing);
            }
        }
    }

    private UserNotificationPreference findPreference(Long userId, String eventType) {
        if (userId == null || !StringUtils.hasText(eventType)) {
            return null;
        }
        return preferenceMapper.selectOne(new LambdaQueryWrapper<UserNotificationPreference>()
                .eq(UserNotificationPreference::getUserId, userId)
                .eq(UserNotificationPreference::getEventType, eventType)
                .last("LIMIT 1"));
    }

    private NotificationPreferenceVO toPreferenceVO(String eventType, UserNotificationPreference preference) {
        NotificationPreferenceVO vo = new NotificationPreferenceVO();
        vo.setEventType(eventType);
        vo.setInAppEnabled(preference == null || preference.getInAppEnabled() == null
                ? 1 : preference.getInAppEnabled());
        vo.setEmailEnabled(preference == null || preference.getEmailEnabled() == null
                ? 1 : preference.getEmailEnabled());
        return vo;
    }
}
