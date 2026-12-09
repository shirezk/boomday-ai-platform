package com.marketing.generator.dto;

import com.marketing.generator.entity.UserNotification;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@Schema(description = "用户站内通知")
public class UserNotificationVO {

    private Long id;
    private Long userId;
    private String type;
    private String bizType;
    private Long bizId;
    private String title;
    private String content;
    private Integer isRead;
    private LocalDateTime createdAt;

    public static UserNotificationVO from(UserNotification entity) {
        if (entity == null) {
            return null;
        }
        UserNotificationVO vo = new UserNotificationVO();
        vo.setId(entity.getId());
        vo.setUserId(entity.getUserId());
        vo.setType(entity.getType());
        vo.setBizType(entity.getBizType());
        vo.setBizId(entity.getBizId());
        vo.setTitle(entity.getTitle());
        vo.setContent(entity.getContent());
        vo.setIsRead(entity.getIsRead());
        vo.setCreatedAt(entity.getCreatedAt());
        return vo;
    }
}
