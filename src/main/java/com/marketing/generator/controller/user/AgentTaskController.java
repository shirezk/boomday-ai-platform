package com.marketing.generator.controller.user;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.marketing.generator.common.BusinessException;
import com.marketing.generator.common.Result;
import com.marketing.generator.common.SecurityUtil;
import com.marketing.generator.dto.agent.AgentActionRequest;
import com.marketing.generator.dto.agent.CreateAgentTaskDTO;
import com.marketing.generator.entity.AgentTask;
import com.marketing.generator.security.ExperienceQuota;
import com.marketing.generator.service.AgentTaskService;
import com.marketing.generator.service.FeaturePointsService;
import com.marketing.generator.service.MembershipBenefitService;
import com.marketing.generator.service.PointsService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

/**
 * AI Agent 对话流引擎 Controller（架构借鉴 AiToEarn Agent 工作流）。
 *
 * <p>提供 7 步工作流的创建（SSE 流式）、列表、详情与 action 执行接口。</p>
 */
@Tag(name = "AI Agent对话")
@SecurityRequirement(name = "Bearer JWT")
@RestController
@RequestMapping("/api/user/agent")
public class AgentTaskController {

    private final AgentTaskService agentTaskService;
    private final FeaturePointsService featurePointsService;
    private final PointsService pointsService;
    private final MembershipBenefitService membershipBenefitService;

    public AgentTaskController(AgentTaskService agentTaskService,
                               FeaturePointsService featurePointsService,
                               PointsService pointsService,
                               MembershipBenefitService membershipBenefitService) {
        this.agentTaskService = agentTaskService;
        this.featurePointsService = featurePointsService;
        this.pointsService = pointsService;
        this.membershipBenefitService = membershipBenefitService;
    }

    @Operation(summary = "创建任务并返回 SSE 流",
            description = "同步创建 agent_task 记录后返回 text/event-stream，"
                    + "首个事件为 task(携带 taskId/title)，后续为 message(5种类型)，最后为 done")
    @PostMapping(value = "/tasks", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    @ExperienceQuota("image")
    public SseEmitter createTask(@RequestBody @Valid CreateAgentTaskDTO dto,
                                  HttpServletResponse response) {
        // 禁用 Nginx 缓冲，确保 SSE 实时推送到客户端
        response.setHeader("X-Accel-Buffering", "no");
        response.setHeader("Cache-Control", "no-cache");
        response.setHeader("Connection", "keep-alive");
        Long userId = SecurityUtil.currentUserId();
        if (userId == null) {
            throw new BusinessException(401, "未登录");
        }
        // 功能开关检查与积分扣除
        String featureCode = "ai_agent_chat";
        membershipBenefitService.requireFeature(userId, featureCode);
        int cost = featurePointsService.getCost(featureCode);
        if (cost > 0) {
            pointsService.deduct(userId, cost, null, null, "AI Agent对话", featureCode);
        }
        return agentTaskService.createAndStream(dto, userId);
    }

    @Operation(summary = "重连订阅任务 SSE 流",
            description = "B2：网络断开后重连。回放已持久化消息，终态任务补发 done；运行中任务继续推送实时事件（同实例）")
    @GetMapping(value = "/tasks/{id}/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public SseEmitter reconnectStream(@PathVariable Long id, HttpServletResponse response) {
        response.setHeader("X-Accel-Buffering", "no");
        response.setHeader("Cache-Control", "no-cache");
        response.setHeader("Connection", "keep-alive");
        Long userId = SecurityUtil.currentUserId();
        if (userId == null) {
            throw new BusinessException(401, "未登录");
        }
        return agentTaskService.reconnectStream(id, userId);
    }

    @Operation(summary = "任务列表", description = "分页查询当前用户的 Agent 任务")
    @GetMapping("/tasks")
    public Result<Page<AgentTask>> listTasks(
            @Parameter(description = "页码(从1开始)") @RequestParam(defaultValue = "1") int page,
            @Parameter(description = "每页条数") @RequestParam(defaultValue = "10") int size) {
        Long userId = SecurityUtil.currentUserId();
        if (userId == null) {
            throw new BusinessException(401, "未登录");
        }
        return Result.success(agentTaskService.listTasks(userId, page, size));
    }

    @Operation(summary = "任务详情", description = "查询任务详情(含 messages JSON)")
    @GetMapping("/tasks/{id}")
    public Result<AgentTask> getTask(@PathVariable Long id) {
        Long userId = SecurityUtil.currentUserId();
        if (userId == null) {
            throw new BusinessException(401, "未登录");
        }
        return Result.success(agentTaskService.getTask(id, userId));
    }

    @Operation(summary = "执行 Action", description = "执行任务中的可执行操作(确认执行/跳过/立即发布/修改内容)")
    @PostMapping("/tasks/{id}/action")
    public Result<Void> executeAction(@PathVariable Long id,
                                       @RequestBody @Valid AgentActionRequest request) {
        Long userId = SecurityUtil.currentUserId();
        if (userId == null) {
            throw new BusinessException(401, "未登录");
        }
        agentTaskService.executeAction(id, request.getActionId(), request.getArgs(), userId);
        return Result.success();
    }
}
