package com.marketing.generator.entity;

import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 用户通知偏好：按事件类型控制站内信与邮件是否发送。
 */
@Data
@TableName("user_notification_preference")
public class UserNotificationPreference {

    @TableId(type = IdType.AUTO)
    private Long id;

    private Long userId;

    /** 事件类型，与 user_notification.type 一致 */
    private String eventType;

    /** 站内信开关 1开 0关 */
    private Integer inAppEnabled;

    /** 邮件开关 1开 0关 */
    private Integer emailEnabled;

    @TableField(fill = FieldFill.INSERT_UPDATE)
    private LocalDateTime updatedAt;
}
