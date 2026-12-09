package com.marketing.generator.controller.user;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.marketing.generator.common.BusinessException;
import com.marketing.generator.common.Result;
import com.marketing.generator.common.SecurityUtil;
import com.marketing.generator.dto.promotion.CreatePromotionTaskDTO;
import com.marketing.generator.dto.promotion.PromotionAcceptVO;
import com.marketing.generator.dto.promotion.PromotionTaskVO;
import com.marketing.generator.dto.TaskBreakdownResultVO;
import com.marketing.generator.service.FeaturePointsService;
import com.marketing.generator.service.MembershipBenefitService;
import com.marketing.generator.service.PointsService;
import com.marketing.generator.service.TaskMarketService;
import com.marketing.generator.service.task.TaskBreakdownService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

/**
 * 任务市场/淘金广场 - 用户侧接口
 */
@Tag(name = "任务市场")
@SecurityRequirement(name = "Bearer JWT")
@RestController
@RequestMapping("/api/user/tasks-market")
public class TaskMarketController {

    private final TaskMarketService taskMarketService;
    private final TaskBreakdownService taskBreakdownService;
    private final FeaturePointsService featurePointsService;
    private final PointsService pointsService;
    private final MembershipBenefitService membershipBenefitService;

    public TaskMarketController(TaskMarketService taskMarketService,
                                TaskBreakdownService taskBreakdownService,
                                FeaturePointsService featurePointsService,
                                PointsService pointsService,
                                MembershipBenefitService membershipBenefitService) {
        this.taskMarketService = taskMarketService;
        this.taskBreakdownService = taskBreakdownService;
        this.featurePointsService = featurePointsService;
        this.pointsService = pointsService;
        this.membershipBenefitService = membershipBenefitService;
    }

    @Operation(summary = "任务列表", description = "支持按平台/结算类型/关键词筛选")
    @GetMapping("/list")
    public Result<Page<PromotionTaskVO>> list(
            @Parameter(description = "平台") @RequestParam(required = false) String platform,
            @Parameter(description = "结算类型: CPS/CPE/CPM") @RequestParam(required = false) String settlementType,
            @Parameter(description = "关键词") @RequestParam(required = false) String keyword,
            @Parameter(description = "页码") @RequestParam(defaultValue = "1") int page,
            @Parameter(description = "每页数量") @RequestParam(defaultValue = "10") int size) {
        return Result.success(taskMarketService.listTasks(platform, settlementType, keyword, page, size));
    }

    @Operation(summary = "任务详情")
    @GetMapping("/{id}")
    public Result<PromotionTaskVO> detail(@Parameter(description = "任务ID") @PathVariable Long id) {
        return Result.success(taskMarketService.getTaskDetail(id));
    }

    @Operation(summary = "创建任务", description = "创建推广任务（扣保证金）")
    @PostMapping("/create")
    public Result<Long> create(@Valid @RequestBody CreatePromotionTaskDTO dto) {
        Long userId = requireLogin();
        return Result.success(taskMarketService.createTask(dto, userId));
    }

    @Operation(summary = "接取任务")
    @PostMapping("/accept/{id}")
    public Result<Void> accept(@Parameter(description = "任务ID") @PathVariable Long id) {
        Long userId = requireLogin();
        taskMarketService.acceptTask(id, userId);
        return Result.success();
    }

    @Operation(summary = "提交内容URL", description = "提交发布内容URL")
    @PostMapping("/accept/{acceptId}/submit")
    public Result<Void> submit(@Parameter(description = "接取记录ID") @PathVariable Long acceptId,
                               @RequestBody Map<String, String> body) {
        Long userId = requireLogin();
        String contentUrl = body == null ? null : body.get("contentUrl");
        taskMarketService.submitContent(acceptId, contentUrl, userId);
        return Result.success();
    }

    @Operation(summary = "我发布的任务")
    @GetMapping("/my")
    public Result<Page<PromotionTaskVO>> myCreated(
            @Parameter(description = "页码") @RequestParam(defaultValue = "1") int page,
            @Parameter(description = "每页数量") @RequestParam(defaultValue = "10") int size) {
        Long userId = requireLogin();
        return Result.success(taskMarketService.myCreatedTasks(userId, page, size));
    }

    @Operation(summary = "我接取的任务")
    @GetMapping("/accepted")
    public Result<Page<PromotionAcceptVO>> myAccepted(
            @Parameter(description = "页码") @RequestParam(defaultValue = "1") int page,
            @Parameter(description = "每页数量") @RequestParam(defaultValue = "10") int size) {
        Long userId = requireLogin();
        return Result.success(taskMarketService.myAcceptedTasks(userId, page, size));
    }

    @Operation(summary = "取消任务", description = "将任务状态改为 cancelled")
    @PostMapping("/{id}/cancel")
    public Result<Void> cancel(@Parameter(description = "任务ID") @PathVariable Long id) {
        Long userId = requireLogin();
        taskMarketService.cancelTask(id, userId);
        return Result.success();
    }

    @Operation(summary = "任务接取记录", description = "任务发布者查看某任务的接取记录")
    @GetMapping("/{id}/accepts")
    public Result<Page<PromotionAcceptVO>> accepts(@Parameter(description = "任务ID") @PathVariable Long id,
                                                   @Parameter(description = "页码") @RequestParam(defaultValue = "1") int page,
                                                   @Parameter(description = "每页数量") @RequestParam(defaultValue = "10") int size) {
        Long userId = requireLogin();
        return Result.success(taskMarketService.listTaskAccepts(id, userId, page, size));
    }

    @Operation(summary = "审核通过接取记录", description = "发布者填写互动量/成交单数，系统按结算类型核定收益")
    @PostMapping("/accept/{acceptId}/approve")
    public Result<Void> approve(@Parameter(description = "接取记录ID") @PathVariable Long acceptId,
                                @RequestBody(required = false) Map<String, Object> body) {
        Long userId = requireLogin();
        Integer engagementCount = null;
        if (body != null && body.get("engagementCount") != null) {
            Object value = body.get("engagementCount");
            if (value instanceof Number number) {
                engagementCount = number.intValue();
            } else {
                try {
                    engagementCount = Integer.parseInt(String.valueOf(value).trim());
                } catch (NumberFormatException e) {
                    throw new BusinessException(400, "互动量必须为整数");
                }
            }
        }
        taskMarketService.approveAccept(acceptId, engagementCount, userId);
        return Result.success();
    }

    @Operation(summary = "驳回接取记录", description = "发布者填写驳回原因，接取人可修改后重新提交")
    @PostMapping("/accept/{acceptId}/reject")
    public Result<Void> reject(@Parameter(description = "接取记录ID") @PathVariable Long acceptId,
                               @RequestBody Map<String, String> body) {
        Long userId = requireLogin();
        String reason = body == null ? null : body.get("reason");
        taskMarketService.rejectAccept(acceptId, reason, userId);
        return Result.success();
    }

    @Operation(summary = "结算接取记录", description = "发布者确认结算，收益发放到接取人账户")
    @PostMapping("/accept/{acceptId}/settle")
    public Result<Void> settle(@Parameter(description = "接取记录ID") @PathVariable Long acceptId) {
        Long userId = requireLogin();
        taskMarketService.settleAccept(acceptId, userId);
        return Result.success();
    }

    @Operation(summary = "AI任务拆解", description = "将复杂任务描述拆解为可执行的子任务列表")
    @PostMapping("/breakdown")
    public Result<TaskBreakdownResultVO> breakdown(@RequestBody java.util.Map<String, String> body) {
        Long userId = requireLogin();
        String title = body == null ? null : body.get("title");
        String description = body == null ? null : body.get("description");
        if ((description == null || description.isBlank()) && title != null) {
            description = title;
        }
        if (description == null || description.isBlank()) {
            throw new BusinessException(400, "任务描述不能为空");
        }
        String featureCode = "task_breakdown";
        membershipBenefitService.requireFeature(userId, featureCode);
        int cost = featurePointsService.getCost(featureCode);
        int actualCost = 0;
        if (cost > 0) {
            actualCost = pointsService.deductWithActual(userId, cost, null, null, "AI任务拆解", featureCode);
        }
        try {
            return Result.success(taskBreakdownService.breakdown(title, description));
        } catch (RuntimeException e) {
            // 拆解失败按实扣积分退款
            if (actualCost > 0) {
                pointsService.recharge(userId, actualCost, "生成失败退还积分", null, featureCode);
            }
            throw e;
        }
    }

    private Long requireLogin() {
        Long userId = SecurityUtil.currentUserId();
        if (userId == null) {
            throw new BusinessException(401, "未登录");
        }
        return userId;
    }
}
