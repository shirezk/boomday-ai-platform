package com.marketing.generator.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.fasterxml.jackson.annotation.JsonProperty;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("chat_sessions")
@Schema(description = "客服会话")
public class ChatSession {

    @TableId(type = IdType.AUTO)
    @Schema(description = "主键ID")
    private Long id;

    @Schema(description = "用户ID")
    private Long userId;

    @Schema(description = "会话标题")
    private String title;

    @Schema(description = "状态: 1进行中 2已结束 3已转人工")
    private Integer status;

    @Schema(description = "来源")
    private String source;

    @Schema(description = "来源页面")
    private String sourcePage;

    @Schema(description = "满意度评分 1-5星")
    private Integer satisfaction;

    @Schema(description = "是否有帮助: 0否 1是")
    private Integer isHelpful;

    @Schema(description = "转人工时间")
    private LocalDateTime transferredAt;

    @Schema(description = "转人工原因")
    private String transferReason;

    @Schema(description = "客服人员ID")
    private Long agentId;

    @Schema(description = "消息总数")
    private Integer messageCount;

    @Schema(description = "用户消息数")
    private Integer userMessageCount;

    @Schema(description = "AI消息数")
    private Integer aiMessageCount;

    @Schema(description = "结束时间")
    private LocalDateTime endedAt;

    @Schema(description = "创建时间")
    private LocalDateTime createTime;

    @Schema(description = "更新时间")
    private LocalDateTime updateTime;

    /**
     * 前端使用的别名：消息总数（与 messageCount 等价）。
     */
    @JsonProperty("totalMessages")
    @Schema(description = "消息总数（前端字段别名，等同于 messageCount）")
    public Integer getTotalMessages() {
        return messageCount;
    }

    /**
     * 前端使用的别名：最后消息时间（与 updateTime 等价）。
     */
    @JsonProperty("lastMessageAt")
    @Schema(description = "最后消息时间（前端字段别名，等同于 updateTime）")
    public LocalDateTime getLastMessageAt() {
        return updateTime;
    }
}
