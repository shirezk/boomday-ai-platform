package com.marketing.generator.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.fasterxml.jackson.annotation.JsonProperty;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("chat_messages")
@Schema(description = "客服消息")
public class ChatMessage {

    @TableId(type = IdType.AUTO)
    @Schema(description = "主键ID")
    private Long id;

    @Schema(description = "会话ID")
    private Long sessionId;

    @Schema(description = "角色: user/assistant/system")
    private String role;

    @Schema(description = "消息内容")
    private String content;

    @Schema(description = "内容类型: text/image/file")
    private String contentType;

    @Schema(description = "RAG来源(JSON字符串)")
    private String ragSources;

    @Schema(description = "模型ID")
    private Long modelId;

    @Schema(description = "提示词版本")
    private Integer promptVersion;

    @Schema(description = "用户反馈: 1点赞 2点踩")
    private Integer userFeedback;

    @Schema(description = "反馈原因")
    private String feedbackReason;

    @Schema(description = "积分消耗")
    private Integer creditCost;

    @Schema(description = "token用量(JSON字符串)")
    private String tokenUsage;

    @Schema(description = "创建时间")
    private LocalDateTime createTime;

    /**
     * 前端使用的别名：RAG 来源分段（与 ragSources 等价）。
     * 前端 ChatCenter.vue 通过 sourceSegments 字段解析引用来源。
     */
    @JsonProperty("sourceSegments")
    @Schema(description = "RAG来源分段（前端字段别名，等同于 ragSources）")
    public String getSourceSegments() {
        return ragSources;
    }
}
