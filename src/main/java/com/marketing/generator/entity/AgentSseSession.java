package com.marketing.generator.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * Agent SSE 会话状态（V64 已建表，B2 激活）。
 * 用于在多实例/重启后识别在线会话并做超时清理。
 */
@Data
@TableName("agent_sse_session")
@Schema(description = "Agent SSE会话状态")
public class AgentSseSession {

    @TableId(type = IdType.AUTO)
    @Schema(description = "主键")
    private Long id;

    @Schema(description = "用户ID")
    private Long userId;

    @Schema(description = "会话唯一键，格式 task:{taskId}")
    private String sessionKey;

    @Schema(description = "关联任务ID")
    private Long taskId;

    @Schema(description = "状态: active/closed/expired")
    private String status;

    @Schema(description = "最近活跃时间")
    private LocalDateTime lastActiveAt;

    @Schema(description = "创建时间")
    private LocalDateTime createdAt;
}
