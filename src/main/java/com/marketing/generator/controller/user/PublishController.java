package com.marketing.generator.controller.user;

import cn.hutool.json.JSONUtil;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.marketing.generator.common.BusinessException;
import com.marketing.generator.common.Result;
import com.marketing.generator.common.SecurityUtil;
import com.marketing.generator.dto.publish.CalendarEventVO;
import com.marketing.generator.dto.publish.CreatePublishDTO;
import com.marketing.generator.dto.publish.PublishFlowVO;
import com.marketing.generator.entity.GenTask;
import com.marketing.generator.entity.PublishFlow;
import com.marketing.generator.entity.PublishRecord;
import com.marketing.generator.mapper.GenTaskMapper;
import com.marketing.generator.mapper.PublishFlowMapper;
import com.marketing.generator.mapper.PublishRecordMapper;
import com.marketing.generator.service.FeaturePointsService;
import com.marketing.generator.service.GenTaskService;
import com.marketing.generator.service.MembershipBenefitService;
import com.marketing.generator.service.PointsService;
import com.marketing.generator.service.PublishService;
import com.marketing.generator.service.TaskRefundService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.util.StringUtils;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDateTime;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * C 端多平台一键发布
 * <p>
 * 创建发布流、查询状态、列表、手动触发定时发布执行。
 */
@Tag(name = "多平台发布")
@SecurityRequirement(name = "Bearer JWT")
@RestController
@RequestMapping("/api/user/publish")
public class PublishController {

    private static final Logger log = LoggerFactory.getLogger(PublishController.class);

    private final PublishService publishService;
    private final PublishFlowMapper publishFlowMapper;
    private final PublishRecordMapper publishRecordMapper;
    private final GenTaskMapper genTaskMapper;
    private final FeaturePointsService featurePointsService;
    private final PointsService pointsService;
    private final GenTaskService genTaskService;
    private final MembershipBenefitService membershipBenefitService;
    private final TaskRefundService taskRefundService;

    public PublishController(PublishService publishService, PublishFlowMapper publishFlowMapper,
                             PublishRecordMapper publishRecordMapper, GenTaskMapper genTaskMapper,
                             FeaturePointsService featurePointsService, PointsService pointsService,
                             GenTaskService genTaskService,
                             MembershipBenefitService membershipBenefitService,
                             TaskRefundService taskRefundService) {
        this.publishService = publishService;
        this.publishFlowMapper = publishFlowMapper;
        this.publishRecordMapper = publishRecordMapper;
        this.genTaskMapper = genTaskMapper;
        this.featurePointsService = featurePointsService;
        this.pointsService = pointsService;
        this.genTaskService = genTaskService;
        this.membershipBenefitService = membershipBenefitService;
        this.taskRefundService = taskRefundService;
    }

    @Operation(summary = "创建发布流", description = "立即发布：scheduledAt 为空或已过期时创建后立即执行；定时发布：scheduledAt 在未来时由调度器到期执行")
    @com.marketing.generator.security.RateLimit(name = "publish-create", limit = 20, windowSeconds = 60)
    @PostMapping("/create")
    public Result<Long> create(@Valid @RequestBody CreatePublishDTO dto) {
        Long userId = requireLogin();
        String featureCode = "marketing:publish";
        membershipBenefitService.requireFeature(userId, featureCode);
        int cost = featurePointsService.getCost(featureCode);
        Long auditTaskId = genTaskService.createTask(userId, "publish", "multi_platform_publish", featureCode, "多平台发布");
        try {
            // 先建任务再扣费，确保扣费流水带 taskId，失败时可完整退回
            if (cost > 0) {
                pointsService.deduct(userId, cost, auditTaskId, null, "多平台发布", featureCode);
            }
            // 保留来源内容任务的模板/品牌归因，发布流本身关联发布任务，便于任务历史同步状态
            if (dto.getGenTaskId() != null) {
                GenTask source = genTaskMapper.selectById(dto.getGenTaskId());
                if (source != null && userId.equals(source.getUserId())) {
                    if (dto.getTemplateId() == null) {
                        dto.setTemplateId(source.getTemplateId());
                    }
                    if (dto.getBrandId() == null) {
                        dto.setBrandId(source.getBrandId());
                    }
                }
            }
            dto.setGenTaskId(auditTaskId);
            Long flowId = publishService.createPublish(dto, userId, auditTaskId);
            boolean immediate = dto.getScheduledAt() == null
                    || !dto.getScheduledAt().isAfter(LocalDateTime.now());
            if (!immediate) {
                // 定时发布在真正执行前保持待执行，避免任务历史提前显示执行中
                GenTask patch = new GenTask();
                patch.setId(auditTaskId);
                patch.setStatus("PENDING");
                patch.setNextRetryAt(dto.getScheduledAt());
                genTaskMapper.updateById(patch);
            }
            if (immediate) {
                try {
                    publishService.executePublish(flowId, userId);
                } catch (Exception e) {
                    // 创建成功但立即执行失败：终止发布流并由任务退款统一补偿，避免重复退款
                    log.warn("立即发布执行失败 flowId={}: {}", flowId, e.getMessage());
                    genTaskService.markFailed(auditTaskId, truncateMessage(e.getMessage(), "发布执行失败"));
                    boolean cancelled = publishService.cancelByTaskId(auditTaskId, userId);
                    if (!cancelled) {
                        taskRefundService.refundTask(auditTaskId, userId, "发布执行失败");
                    }
                }
            }
            return Result.success(flowId);
        } catch (RuntimeException e) {
            genTaskService.markFailed(auditTaskId, truncateMessage(e.getMessage(), "发布创建失败"));
            taskRefundService.refundTask(auditTaskId, userId, "发布创建失败");
            throw e;
        }
    }

    private String truncateMessage(String message, String fallback) {
        String text = StringUtils.hasText(message) ? message : fallback;
        return text.length() > 500 ? text.substring(0, 500) : text;
    }

    @Operation(summary = "查询发布状态", description = "返回发布流及各平台发布记录")
    @GetMapping("/status/{id}")
    public Result<PublishFlowVO> status(@Parameter(description = "发布流ID") @PathVariable Long id) {
        Long userId = requireLogin();
        return Result.success(publishService.getStatus(id, userId));
    }

    @Operation(summary = "发布列表", description = "按创建时间倒序分页")
    @GetMapping("/list")
    public Result<Page<PublishFlowVO>> list(
            @Parameter(description = "页码") @RequestParam(defaultValue = "1") int page,
            @Parameter(description = "每页数量") @RequestParam(defaultValue = "10") int size) {
        Long userId = requireLogin();
        return Result.success(publishService.listPublishes(userId, page, size));
    }

    @Operation(summary = "手动触发/重试执行", description = "定时发布可手动提前触发；失败或部分成功可重试未成功的平台")
    @PostMapping("/{id}/execute")
    public Result<Void> execute(@Parameter(description = "发布流ID") @PathVariable Long id) {
        Long userId = requireLogin();
        publishService.executePublish(id, userId);
        return Result.success();
    }

    @Operation(summary = "内容发布日历", description = "返回当前用户指定月份所有已计划(scheduledAt 非空)的发布流")
    @GetMapping("/calendar")
    public Result<List<CalendarEventVO>> calendar(
            @Parameter(description = "年份", example = "2026") @RequestParam int year,
            @Parameter(description = "月份(1-12)", example = "7") @RequestParam int month) {
        Long userId = requireLogin();
        if (month < 1 || month > 12) {
            throw new BusinessException(400, "月份必须在 1-12 之间");
        }
        if (year < 1970 || year > 2100) {
            throw new BusinessException(400, "年份不合法");
        }
        YearMonth ym = YearMonth.of(year, month);
        LocalDateTime start = ym.atDay(1).atStartOfDay();
        LocalDateTime end = ym.plusMonths(1).atDay(1).atStartOfDay();

        LambdaQueryWrapper<PublishFlow> wrapper = new LambdaQueryWrapper<PublishFlow>()
                .eq(PublishFlow::getUserId, userId)
                .isNotNull(PublishFlow::getScheduledAt)
                .ge(PublishFlow::getScheduledAt, start)
                .lt(PublishFlow::getScheduledAt, end)
                .orderByAsc(PublishFlow::getScheduledAt);
        List<PublishFlow> flows = publishFlowMapper.selectList(wrapper);

        // 一次性加载本月发布记录，用于详情展示原帖来源链接
        Map<Long, List<PublishRecord>> recordsByFlow = new HashMap<>();
        if (flows != null && !flows.isEmpty()) {
            List<Long> flowIds = new ArrayList<>(flows.size());
            for (PublishFlow flow : flows) {
                flowIds.add(flow.getId());
            }
            List<PublishRecord> records = publishRecordMapper.selectList(
                    new LambdaQueryWrapper<PublishRecord>().in(PublishRecord::getFlowId, flowIds));
            if (records != null) {
                for (PublishRecord record : records) {
                    recordsByFlow.computeIfAbsent(record.getFlowId(), k -> new ArrayList<>()).add(record);
                }
            }
        }

        List<CalendarEventVO> events = new ArrayList<>();
        if (flows != null) {
            for (PublishFlow flow : flows) {
                events.add(toCalendarEvent(flow, recordsByFlow.get(flow.getId())));
            }
        }
        return Result.success(events);
    }

    @Operation(summary = "改期", description = "修改发布流的定时发布时间(仅限本人发布流)")
    @PutMapping("/{id}/reschedule")
    public Result<Void> reschedule(
            @Parameter(description = "发布流ID") @PathVariable Long id,
            @Parameter(description = "新的定时发布时间") @RequestParam LocalDateTime scheduledAt) {
        Long userId = requireLogin();
        if (id == null) {
            throw new BusinessException(400, "发布流ID不能为空");
        }
        if (scheduledAt == null) {
            throw new BusinessException(400, "定时发布时间不能为空");
        }
        PublishFlow flow = publishFlowMapper.selectById(id);
        if (flow == null) {
            throw new BusinessException(404, "发布流不存在");
        }
        if (!flow.getUserId().equals(userId)) {
            throw new BusinessException(403, "无权操作该发布流");
        }
        if (com.marketing.generator.service.impl.PublishStatusResolver.PUBLISHING.equalsIgnoreCase(flow.getStatus())
                || com.marketing.generator.service.impl.PublishStatusResolver.CANCELLED.equalsIgnoreCase(flow.getStatus())
                || com.marketing.generator.service.impl.PublishStatusResolver.COMPLETED.equalsIgnoreCase(flow.getStatus())
                || com.marketing.generator.service.impl.PublishStatusResolver.PARTIAL_SUCCESS.equalsIgnoreCase(flow.getStatus())) {
            throw new BusinessException(409, "当前发布流状态不允许改期");
        }
        LambdaUpdateWrapper<PublishFlow> update = new LambdaUpdateWrapper<PublishFlow>()
                .eq(PublishFlow::getId, id)
                .eq(PublishFlow::getUserId, userId)
                .set(PublishFlow::getScheduledAt, scheduledAt);
        publishFlowMapper.update(null, update);
        return Result.success();
    }

    @Operation(summary = "取消发布", description = "仅尚未开始执行的发布流可取消；执行中或已结束的不可取消")
    @PostMapping("/{id}/cancel")
    public Result<Void> cancel(@Parameter(description = "发布流ID") @PathVariable Long id) {
        publishService.cancelPublish(id, requireLogin());
        return Result.success();
    }

    @Operation(summary = "暂停发布", description = "将待发布的发布流转为暂停，调度器不再领取；可恢复")
    @PostMapping("/{id}/pause")
    public Result<Void> pause(@Parameter(description = "发布流ID") @PathVariable Long id) {
        publishService.pausePublish(id, requireLogin());
        return Result.success();
    }

    @Operation(summary = "恢复发布", description = "将暂停的发布流恢复为待发布")
    @PostMapping("/{id}/resume")
    public Result<Void> resume(@Parameter(description = "发布流ID") @PathVariable Long id) {
        publishService.resumePublish(id, requireLogin());
        return Result.success();
    }

    @Operation(summary = "复制发布流", description = "以原发布流的内容/平台/账号/定时时间创建一条新的待审核发布流，返回新发布流ID")
    @PostMapping("/{id}/copy")
    public Result<Long> copy(@Parameter(description = "发布流ID") @PathVariable Long id) {
        Long userId = requireLogin();
        String featureCode = "marketing:publish";
        membershipBenefitService.requireFeature(userId, featureCode);
        int cost = featurePointsService.getCost(featureCode);
        boolean deducted = false;
        if (cost > 0) {
            pointsService.deduct(userId, cost, null, null, "复制发布流", featureCode);
            deducted = true;
        }
        try {
            Long newFlowId = publishService.copyPublish(id, userId);
            return Result.success(newFlowId);
        } catch (RuntimeException e) {
            if (deducted) {
                pointsService.recharge(userId, cost, "复制发布失败退款", null, featureCode);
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

    /**
     * 将 PublishFlow 转为日历事件视图，platforms JSON 字符串解析为 List。
     */
    private CalendarEventVO toCalendarEvent(PublishFlow flow, List<PublishRecord> records) {
        CalendarEventVO vo = new CalendarEventVO();
        vo.setId(flow.getId());
        vo.setTitle(flow.getTitle());
        vo.setPlatforms(parsePlatforms(flow.getPlatforms()));
        vo.setScheduledAt(flow.getScheduledAt());
        vo.setStatus(flow.getStatus());
        vo.setAuditStatus(flow.getAuditStatus());
        vo.setBody(flow.getBody());
        if (records != null) {
            for (PublishRecord record : records) {
                if (StringUtils.hasText(record.getPostUrl())) {
                    vo.getSourceLinks().add(new CalendarEventVO.SourceLink(
                            record.getPlatform(), record.getPostUrl()));
                }
            }
        }
        return vo;
    }

    private List<String> parsePlatforms(String json) {
        if (!StringUtils.hasText(json)) {
            return Collections.emptyList();
        }
        try {
            return JSONUtil.toList(json, String.class);
        } catch (Exception e) {
            return Collections.emptyList();
        }
    }
}
