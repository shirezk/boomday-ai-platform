package com.marketing.generator.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("gen_task")
@Schema(description = "生成任务")
public class GenTask {

    @TableId(type = IdType.AUTO)
    @Schema(description = "主键ID")
    private Long id;

    @Schema(description = "所属模块, 默认 marketing")
    private String module;

    @Schema(description = "任务类型, 默认 content_generate")
    private String taskType;

    @Schema(description = "用户ID")
    private Long userId;

    @Schema(description = "目标平台")
    private String platform;

    @Schema(description = "品牌")
    private String brand;

    @Schema(description = "关联品牌ID")
    private Long brandId;

    @Schema(description = "关联模板ID")
    private Long templateId;

    @Schema(description = "所属工作空间ID")
    private Long workspaceId;

    @Schema(description = "生成时品牌快照JSON")
    private String brandSnapshot;

    @Schema(description = "热点话题")
    private String hotTopic;

    @Schema(description = "视频模型")
    private String videoModel;

    @Schema(description = "第三方任务ID")
    private String thirdPartyTaskId;

    @Schema(description = "是否生成配图: 1是 0否")
    private Integer withImage;

    @Schema(description = "大模型编码")
    private String llmModel;

    private String userPrompt;

    private String imagePrompt;

    private String fullPrompt;

    private Integer promptTokens;

    private Integer completionTokens;

    private Integer totalTokens;

    private String status;

    private Long durationMs;

    private String errorMsg;

    @Schema(description = "输出文件URL")
    private String outputUrl;

    @Schema(description = "积分消耗明细(JSON字符串)")
    private String creditCostDetail;

    @Schema(description = "执行租约持有者")
    private String lockedBy;

    @Schema(description = "执行租约到期时间")
    private LocalDateTime lockedUntil;

    @Schema(description = "已尝试次数")
    private Integer attemptCount;

    @Schema(description = "B3 取消信号: 1 表示用户请求取消运行中任务, 检查点检测到后置 CANCELLED 并清零")
    private Integer cancelRequested;

    @Schema(description = "下次重试时间")
    private LocalDateTime nextRetryAt;

    @Schema(description = "最近一次错误")
    private String lastError;

    @Schema(description = "原始生成请求快照(JSON)，用于重跑")
    private String requestJson;

    @Schema(description = "重跑来源任务ID")
    private Long retryOfTaskId;

    @Schema(description = "已退回积分")
    private Integer refundedPoints;

    @Schema(description = "积分退款时间")
    private LocalDateTime pointsRefundedAt;

    @Schema(description = "父任务ID")
    private Long parentTaskId;

    @Schema(description = "关联会话ID")
    private Long sessionId;

    private LocalDateTime createTime;

    private LocalDateTime updateTime;

    private LocalDateTime finishTime;
}
