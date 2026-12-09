package com.marketing.generator.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

@Data
@Schema(description = "任务分页查询")
public class TaskPageQuery {

    @Schema(description = "页码", example = "1")
    private Long current = 1L;

    @Schema(description = "每页条数", example = "10")
    private Long size = 10L;

    @Schema(description = "目标平台(可选)", example = "小红书")
    private String platform;

    @Schema(description = "所属模块(可选): marketing/chatbot 等", example = "marketing")
    private String module;

    @Schema(description = "任务类型(可选)", example = "video_agent_script")
    private String taskType;

    @Schema(description = "父任务ID(可选), 传入则只查询该父任务的子任务", example = "100")
    private Long parentTaskId;

    @Schema(description = "任务状态(可选): PENDING/RUNNING/SUCCESS/FAILED", example = "SUCCESS")
    private String status;

    @Schema(description = "开始日期(可选, yyyy-MM-dd)", example = "2025-01-01")
    private String startDate;

    @Schema(description = "结束日期(可选, yyyy-MM-dd)", example = "2025-01-31")
    private String endDate;

    @Schema(description = "用户ID(可选)", example = "1")
    private Long userId;

    @Schema(description = "品牌名模糊筛选(可选)", example = "小米")
    private String brand;

    @Schema(description = "模型筛选(可选)", example = "gpt-4")
    private String llmModel;

    @Schema(description = "是否返回任务结果列表(默认 true)，列表页可传 false 以减小响应体", example = "true")
    private Boolean includeResults = true;
}
