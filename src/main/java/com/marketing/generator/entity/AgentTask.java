package com.marketing.generator.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * AI Agent 任务实体（架构借鉴 AiToEarn Agent 工作流）。
 * messages 字段以 JSON 字符串形式存储 AgentMessage 列表，
 * 包含 text / step / action / error / progress 五种消息类型。
 */
@Data
@TableName("agent_task")
@Schema(description = "AI Agent任务")
public class AgentTask {

    @TableId(type = IdType.AUTO)
    @Schema(description = "主键")
    private Long id;

    @Schema(description = "用户ID")
    private Long userId;

    @Schema(description = "任务标题(首条消息前30字)")
    private String title;

    @Schema(description = "消息列表JSON(包含所有text/step/action/error/progress消息)")
    private String messages;

    @Schema(description = "状态: pending/running/completed/failed")
    private String status;

    @Schema(description = "创建时间")
    private LocalDateTime createdAt;

    @Schema(description = "更新时间")
    private LocalDateTime updatedAt;
}
