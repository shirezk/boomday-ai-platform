package com.marketing.generator.dto;

import com.marketing.generator.entity.GenTask;
import com.marketing.generator.entity.GenTaskResult;
import com.marketing.generator.entity.SysPointsLog;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;
import java.util.Collections;
import java.util.List;
import java.util.stream.Collectors;

@Data
@Schema(description = "任务详情")
public class TaskVO {

    @Schema(description = "任务ID", example = "1")
    private Long id;

    @Schema(description = "用户ID", example = "1")
    private Long userId;

    @Schema(description = "所属模块", example = "video_agent")
    private String module;

    @Schema(description = "任务类型", example = "video_agent_script")
    private String taskType;

    @Schema(description = "父任务ID", example = "100")
    private Long parentTaskId;

    @Schema(description = "第三方任务ID")
    private String thirdPartyTaskId;

    @Schema(description = "输出文件URL")
    private String outputUrl;

    @Schema(description = "目标平台", example = "小红书")
    private String platform;

    @Schema(description = "品牌", example = "花西子")
    private String brand;

    @Schema(description = "关联品牌ID")
    private Long brandId;

    @Schema(description = "关联模板ID")
    private Long templateId;

    @Schema(description = "热点话题", example = "夏季防晒")
    private String hotTopic;

    @Schema(description = "视频模型", example = "cogvideox")
    private String videoModel;

    @Schema(description = "是否生成配图", example = "1")
    private Integer withImage;

    @Schema(description = "大模型编码", example = "deepseek-v4-pro")
    private String llmModel;

    @Schema(description = "用户自定义提示词")
    private String userPrompt;

    @Schema(description = "AI图片生成提示词")
    private String imagePrompt;

    @Schema(description = "完整Prompt(system+user拼接)")
    private String fullPrompt;

    @Schema(description = "输入Token数")
    private Integer promptTokens;

    @Schema(description = "输出Token数")
    private Integer completionTokens;

    @Schema(description = "总Token数")
    private Integer totalTokens;

    @Schema(description = "任务状态: PENDING/RUNNING/SUCCESS/FAILED", example = "SUCCESS")
    private String status;

    @Schema(description = "执行耗时(毫秒)", example = "12345")
    private Long durationMs;

    @Schema(description = "错误信息", example = "")
    private String errorMsg;

    @Schema(description = "已尝试次数")
    private Integer attemptCount;

    @Schema(description = "下次重试时间")
    private LocalDateTime nextRetryAt;

    @Schema(description = "最近一次错误")
    private String lastError;

    @Schema(description = "所属工作空间ID")
    private Long workspaceId;

    @Schema(description = "积分消耗明细(JSON字符串)")
    private String creditCostDetail;

    @Schema(description = "已退回积分")
    private Integer refundedPoints;

    @Schema(description = "重跑来源任务ID")
    private Long retryOfTaskId;

    @Schema(description = "创建时间", example = "2025-06-23T10:00:00")
    private LocalDateTime createTime;

    @Schema(description = "完成时间", example = "2025-06-23T10:00:12")
    private LocalDateTime finishTime;

    @Schema(description = "任务结果列表")
    private List<TaskResultVO> results;

    @Schema(description = "积分扣除明细")
    private List<PointsLogVO> pointsLogs;

    @Schema(description = "子任务列表(仅详情接口返回)")
    private List<TaskVO> subTasks;

    public static TaskVO from(GenTask task, List<GenTaskResult> results) {
        return from(task, results, null);
    }

    public static TaskVO from(GenTask task, List<GenTaskResult> results, List<SysPointsLog> pointsLogs) {
        TaskVO vo = new TaskVO();
        vo.setId(task.getId());
        vo.setUserId(task.getUserId());
        vo.setModule(task.getModule());
        vo.setTaskType(task.getTaskType());
        vo.setParentTaskId(task.getParentTaskId());
        vo.setThirdPartyTaskId(task.getThirdPartyTaskId());
        vo.setOutputUrl(task.getOutputUrl());
        vo.setPlatform(task.getPlatform());
        vo.setBrand(task.getBrand());
        vo.setBrandId(task.getBrandId());
        vo.setTemplateId(task.getTemplateId());
        vo.setHotTopic(task.getHotTopic());
        vo.setVideoModel(task.getVideoModel());
        vo.setWithImage(task.getWithImage());
        vo.setLlmModel(task.getLlmModel());
        vo.setUserPrompt(task.getUserPrompt());
        vo.setImagePrompt(task.getImagePrompt());
        vo.setFullPrompt(task.getFullPrompt());
        vo.setPromptTokens(task.getPromptTokens());
        vo.setCompletionTokens(task.getCompletionTokens());
        vo.setTotalTokens(task.getTotalTokens());
        vo.setStatus(task.getStatus());
        vo.setDurationMs(task.getDurationMs());
        vo.setErrorMsg(task.getErrorMsg());
        vo.setAttemptCount(task.getAttemptCount());
        vo.setNextRetryAt(task.getNextRetryAt());
        vo.setLastError(task.getLastError());
        vo.setWorkspaceId(task.getWorkspaceId());
        vo.setCreditCostDetail(task.getCreditCostDetail());
        vo.setRefundedPoints(task.getRefundedPoints());
        vo.setRetryOfTaskId(task.getRetryOfTaskId());
        vo.setCreateTime(task.getCreateTime());
        vo.setFinishTime(task.getFinishTime());
        if (results == null || results.isEmpty()) {
            vo.setResults(Collections.emptyList());
        } else {
            vo.setResults(results.stream().map(TaskResultVO::from).collect(Collectors.toList()));
        }
        if (pointsLogs == null || pointsLogs.isEmpty()) {
            vo.setPointsLogs(Collections.emptyList());
        } else {
            vo.setPointsLogs(pointsLogs.stream().map(PointsLogVO::from).collect(Collectors.toList()));
        }
        return vo;
    }
}
