package com.marketing.generator.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 用户客服配置：按用户+工作空间保存，支持跨设备读取。
 */
@Data
@TableName("user_chatbot_config")
public class UserChatbotConfig {

    @TableId(type = IdType.AUTO)
    private Long id;

    private Long userId;

    private Long workspaceId;

    private String configJson;

    private LocalDateTime createdAt;

    private LocalDateTime updatedAt;
}
