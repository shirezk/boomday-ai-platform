package com.marketing.generator.workflow;

import cn.hutool.json.JSONObject;
import cn.hutool.json.JSONUtil;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.marketing.generator.common.BusinessException;
import com.marketing.generator.dto.GenerateResult;
import com.marketing.generator.entity.WorkflowArtifact;
import com.marketing.generator.entity.WorkflowRun;
import com.marketing.generator.entity.WorkflowStepRun;
import com.marketing.generator.mapper.WorkflowRunMapper;
import com.marketing.generator.mapper.WorkflowStepRunMapper;
import com.marketing.generator.service.ExperienceModeService;
import com.marketing.generator.service.FeaturePointsService;
import com.marketing.generator.service.GenTaskService;
import com.marketing.generator.service.MembershipBenefitService;
import com.marketing.generator.service.NotificationService;
import com.marketing.generator.service.PointsService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * 工作流执行引擎：顺序执行步骤、分步计费、失败退款、事件推送。
 */
@Slf4j
@Service
public class WorkflowEngine {

    private final WorkflowTemplateRegistry registry;
    private final WorkflowQuoteService quoteService;
    private final WorkflowEventService eventService;
    private final WorkflowArtifactService artifactService;
    private final WorkflowRunMapper runMapper;
    private final WorkflowStepRunMapper stepMapper;
    private final GenTaskService genTaskService;
    private final PointsService pointsService;
    private final FeaturePointsService featurePointsService;
    private final NotificationService notificationService;
    private final WorkflowModelResolver modelResolver;
    private final ExperienceModeService experienceModeService;
    private final MembershipBenefitService membershipBenefitService;
    private final Executor executor;
    private final Map<String, WorkflowStepHandler> handlers = new LinkedHashMap<>();
    private final Map<Long, AtomicBoolean> cancelFlags = new ConcurrentHashMap<>();
    private final Map<Long, CompletableFuture<String>> checkpoints = new ConcurrentHashMap<>();
    private final Set<Long> running = ConcurrentHashMap.newKeySet();

    public WorkflowEngine(WorkflowTemplateRegistry registry,
                          WorkflowQuoteService quoteService,
                          WorkflowEventService eventService,
                          WorkflowArtifactService artifactService,
                          WorkflowRunMapper runMapper,
                          WorkflowStepRunMapper stepMapper,
                          GenTaskService genTaskService,
                          PointsService pointsService,
                          FeaturePointsService featurePointsService,
                          NotificationService notificationService,
                          WorkflowModelResolver modelResolver,
                          ExperienceModeService experienceModeService,
                          MembershipBenefitService membershipBenefitService,
                          @Qualifier("workflowRunExecutor") Executor executor,
                          List<WorkflowStepHandler> stepHandlers) {
        this.registry = registry;
        this.quoteService = quoteService;
        this.eventService = eventService;
        this.artifactService = artifactService;
        this.runMapper = runMapper;
        this.stepMapper = stepMapper;
        this.genTaskService = genTaskService;
        this.pointsService = pointsService;
        this.featurePointsService = featurePointsService;
        this.notificationService = notificationService;
        this.modelResolver = modelResolver;
        this.experienceModeService = experienceModeService;
        this.membershipBenefitService = membershipBenefitService;
        this.executor = executor;
        for (WorkflowStepHandler handler : stepHandlers) {
            handlers.put(handler.type(), handler);
        }
    }

    public void submit(Long runId) {
        executor.execute(() -> execute(runId));
    }

    public void cancel(Long runId) {
        WorkflowRun run = runMapper.selectById(runId);
        if (run == null) {
            return;
        }
        WorkflowRun update = new WorkflowRun();
        update.setId(runId);
        update.setCancelRequested(1);
        runMapper.updateById(update);
        cancelFlags.computeIfAbsent(runId, key -> new AtomicBoolean()).set(true);
        CompletableFuture<String> future = checkpoints.get(runId);
        if (future != null && !future.isDone()) {
            future.complete("cancel");
        }
    }

    public void confirmCheckpoint(Long runId, String action) {
        CompletableFuture<String> future = checkpoints.get(runId);
        if (future != null && !future.isDone()) {
            future.complete(action == null ? "confirm" : action);
        }
    }

    public void execute(Long runId) {
        if (!running.add(runId)) {
            return;
        }
        try {
            doExecute(runId);
        } catch (Exception e) {
            log.error("工作流执行失败 runId={}", runId, e);
            failRun(runId, e.getMessage());
        } finally {
            running.remove(runId);
            checkpoints.remove(runId);
        }
    }

    private void doExecute(Long runId) {
        WorkflowRun run = runMapper.selectById(runId);
        if (run == null) {
            return;
        }
        if (List.of("success", "partial_success", "failed", "cancelled").contains(run.getStatus())) {
            return;
        }
        WorkflowDefinition definition = definition(run);
        if (definition == null) {
            failRun(runId, "工作流模板不存在");
            return;
        }
        Map<String, Object> payload = parsePayload(run.getInputJson());
        Map<String, Object> input = map(payload.get("input"));
        Map<String, Object> options = map(payload.get("options"));
        AtomicBoolean cancelled = cancelFlags.computeIfAbsent(runId, key -> new AtomicBoolean(false));
        if (Integer.valueOf(1).equals(run.getCancelRequested())) {
            cancelled.set(true);
        }

        List<WorkflowStepRun> steps = stepMapper.selectList(new LambdaQueryWrapper<WorkflowStepRun>()
                .eq(WorkflowStepRun::getRunId, runId)
                .orderByAsc(WorkflowStepRun::getSeq));
        Map<String, Map<String, Object>> stepOutputs = new LinkedHashMap<>();
        for (WorkflowStepRun step : steps) {
            if ("success".equals(step.getStatus()) && StringUtils.hasText(step.getOutputJson())) {
                stepOutputs.put(step.getStepKey(), map(JSONUtil.parseObj(step.getOutputJson())));
            }
        }

        LocalDateTime startedAt = run.getStartedAt() == null ? LocalDateTime.now() : run.getStartedAt();
        WorkflowRun update = new WorkflowRun();
        update.setId(runId);
        update.setStatus("running");
        update.setStartedAt(startedAt);
        update.setErrorCode(null);
        update.setErrorMsg(null);
        runMapper.updateById(update);
        run.setStatus("running");
        run.setStartedAt(startedAt);
        emitRun(run, steps.size());

        int totalPoints = 0;
        int failed = 0;
        int success = 0;
        for (WorkflowStepRun step : steps) {
            if ("success".equals(step.getStatus()) || "skipped".equals(step.getStatus())) {
                totalPoints += step.getPointsCost() == null ? 0 : step.getPointsCost();
                if ("success".equals(step.getStatus())) {
                    success++;
                }
                continue;
            }
            // 只有被重试动作重置为 pending 的失败步骤才会再次执行
            if ("failed".equals(step.getStatus()) || "cancelled".equals(step.getStatus())) {
                continue;
            }
            if (cancelled.get()) {
                markStep(step, "cancelled", null, null, null);
                emitStep(run, step, steps.size());
                continue;
            }
            WorkflowDefinition.StepDef stepDef = findStep(definition, step.getStepKey());
            if (stepDef == null) {
                markStep(step, "failed", "STEP_MISSING", "步骤定义不存在", null);
                failed++;
                emitError(runId, step.getStepKey(), "STEP_MISSING", "步骤定义不存在", false);
                continue;
            }
            boolean optional = step.getOptional() != null && step.getOptional() == 1;
            if (optional && !optionalEnabled(stepDef, options)) {
                markStep(step, "skipped", null, null, null);
                emitStep(run, step, steps.size());
                continue;
            }
            if (!dependenciesSatisfied(definition, stepDef, steps)) {
                markStep(step, "blocked", "DEPENDENCY_FAILED", "前置步骤未成功", null);
                emitStep(run, step, steps.size());
                continue;
            }
            if (stepDef.isCheckpoint() && boolOption(options.get("checkpoint"), false)) {
                CheckpointOutcome outcome = waitCheckpoint(run, step, stepDef);
                if ("skip".equals(outcome.action())) {
                    markStep(step, "skipped", null,
                            outcome.timedOut() ? "超时自动跳过" : null, null);
                    emitStep(run, step, steps.size());
                    continue;
                }
                if ("cancel".equals(outcome.action())) {
                    cancel(runId);
                    markStep(step, "cancelled", null, "用户取消", null);
                    emitStep(run, step, steps.size());
                    continue;
                }
                // 检查点期间可能修改了上游脚本，重新读取成功步骤输出
                refreshStepOutputs(runId, stepOutputs);
            }
            if (!featurePointsService.isFeatureEnabled(stepDef.getFeatureCode())) {
                if (optional) {
                    markStep(step, "skipped", "FEATURE_DISABLED",
                            stepDef.getName() + " 暂未开放，已自动跳过", null);
                } else {
                    markStep(step, "failed", "FEATURE_DISABLED", stepDef.getName() + " 暂未开放", null);
                    failed++;
                    emitError(runId, step.getStepKey(), "FEATURE_DISABLED",
                            stepDef.getName() + " 暂未开放", false);
                }
                emitStep(run, step, steps.size());
                continue;
            }
            if (StringUtils.hasText(stepDef.getFeatureCode())
                    && !membershipBenefitService.isFeatureAvailable(run.getUserId(), stepDef.getFeatureCode())) {
                if (optional) {
                    markStep(step, "skipped", "PERMISSION_DENIED",
                            stepDef.getName() + " 需要更高会员等级，已自动跳过", null);
                } else {
                    markStep(step, "failed", "PERMISSION_DENIED",
                            stepDef.getName() + " 需要更高会员等级", null);
                    failed++;
                    emitError(runId, step.getStepKey(), "PERMISSION_DENIED",
                            stepDef.getName() + " 需要更高会员等级", false);
                }
                emitStep(run, step, steps.size());
                continue;
            }
            String modelType = WorkflowModelResolver.requiredModelType(stepDef.getType());
            if (modelType != null && !modelResolver.available(modelType)) {
                if (optional) {
                    markStep(step, "skipped", "MODEL_UNAVAILABLE",
                            stepDef.getName() + " 所需模型暂不可用，已自动跳过", null);
                } else {
                    markStep(step, "failed", "MODEL_UNAVAILABLE",
                            stepDef.getName() + " 所需模型暂不可用", null);
                    failed++;
                    emitError(runId, step.getStepKey(), "MODEL_UNAVAILABLE",
                            stepDef.getName() + " 所需模型暂不可用", false);
                }
                emitStep(run, step, steps.size());
                continue;
            }
            String experienceCategory = experienceCategory(stepDef.getType());
            if (experienceCategory != null) {
                try {
                    experienceModeService.check(run.getUserId(), experienceCategory);
                } catch (BusinessException e) {
                    markStep(step, "failed", "EXPERIENCE_QUOTA_EXCEEDED", e.getMessage(), null);
                    failed++;
                    emitError(runId, step.getStepKey(), "EXPERIENCE_QUOTA_EXCEEDED", e.getMessage(), false);
                    emitStep(run, step, steps.size());
                    continue;
                }
            }
            int previousAttempts = step.getAttempts() == null ? 0 : step.getAttempts();
            if (previousAttempts >= 3) {
                markStep(step, "failed", "CIRCUIT_OPEN",
                        stepDef.getName() + " 连续失败 3 次，已自动熔断，请联系客服", null);
                failed++;
                emitError(runId, step.getStepKey(), "CIRCUIT_OPEN",
                        "该步骤连续失败 3 次，已自动熔断，请联系客服", false);
                emitStep(run, step, steps.size());
                continue;
            }

            int count = quoteService.count(definition, stepDef, input, quality(options));
            int cost = Math.max(0, featurePointsService.getCost(stepDef.getFeatureCode())) * count;
            Long taskId = createStepTask(run, stepDef);
            int actualCost = 0;
            if (cost > 0) {
                try {
                    actualCost = pointsService.deductWithActual(run.getUserId(), cost, taskId,
                            stepDef.getFeatureCode(), "工作流步骤: " + stepDef.getName(), "workflow_agent");
                } catch (BusinessException e) {
                    markStep(step, "failed", "POINTS_INSUFFICIENT", e.getMessage(), taskId);
                    genTaskService.markFailed(taskId, e.getMessage());
                    failed++;
                    emitError(runId, step.getStepKey(), "POINTS_INSUFFICIENT", e.getMessage(), false);
                    emitStep(run, step, steps.size());
                    continue;
                }
            }

            step.setTaskId(taskId);
            step.setPointsCost(actualCost);
            markStep(step, "running", null, null, taskId);
            run.setCurrentStepKey(step.getStepKey());
            updateCurrentStep(runId, step.getStepKey());
            emitStep(run, step, steps.size());
            emitProgress(runId, step.getStepKey(), 5, "开始执行");

            WorkflowStepResult result = null;
            WorkflowStepException lastError = null;
            int attempts = 0;
            int maxAttempts = Math.max(1, stepDef.getMaxAttempts());
            while (attempts < maxAttempts) {
                attempts++;
                try {
                    WorkflowStepContext context = WorkflowStepContext.builder()
                            .run(run)
                            .step(step)
                            .definition(definition)
                            .stepDef(stepDef)
                            .input(input)
                            .stepOutputs(stepOutputs)
                            .quality(quality(options))
                            .userId(run.getUserId())
                            .taskId(taskId)
                            .cancelled(cancelled::get)
                            .progress(message -> emitProgress(runId, step.getStepKey(), 50, message))
                            .build();
                    WorkflowStepHandler handler = handlers.get(stepDef.getType());
                    if (handler == null) {
                        throw new WorkflowStepException("HANDLER_MISSING",
                                "未实现的步骤类型: " + stepDef.getType(), false);
                    }
                    result = handler.execute(context);
                    break;
                } catch (WorkflowStepException e) {
                    lastError = e;
                    if (!e.isRetryable() || attempts >= maxAttempts) {
                        break;
                    }
                    sleep(attempts == 1 ? 2000L : 5000L);
                } catch (Exception e) {
                    lastError = new WorkflowStepException("STEP_ERROR", e.getMessage(), true);
                    if (attempts >= maxAttempts) {
                        break;
                    }
                    sleep(attempts == 1 ? 2000L : 5000L);
                }
            }

            if (result == null) {
                String message = lastError == null ? "步骤执行失败" : lastError.getMessage();
                String code = lastError == null ? "STEP_FAILED" : lastError.getCode();
                boolean userCancelled = cancelled.get();
                String status = userCancelled ? "cancelled" : "failed";
                if (!userCancelled && actualCost > 0) {
                    pointsService.recharge(run.getUserId(), actualCost, "工作流步骤失败退款", null, "workflow_agent");
                    step.setPointsCost(0);
                }
                markStep(step, status, userCancelled ? "CANCELLED" : code,
                        userCancelled ? "用户取消，执行中步骤按策略不退款" : message, taskId);
                genTaskService.markFailed(taskId, message);
                if (!userCancelled) {
                    failed++;
                    emitError(runId, step.getStepKey(), code, message,
                            lastError == null || lastError.isRetryable());
                }
                emitStep(run, step, steps.size());
                continue;
            }

            List<WorkflowArtifact> artifacts = artifactService.saveAll(runId, step.getId(), result.getArtifacts());
            Map<String, Object> output = result.getOutputs() == null ? new LinkedHashMap<>() : result.getOutputs();
            stepOutputs.put(step.getStepKey(), output);
            step.setOutputJson(JSONUtil.toJsonStr(output));
            markStep(step, "success", null, null, taskId);
            totalPoints += actualCost;
            success++;
            for (WorkflowArtifact artifact : artifacts) {
                eventService.publish(runId, "artifact", artifactService.toVO(artifact));
            }
            genTaskService.markSuccess(taskId, generateResult(artifacts));
            if (experienceCategory != null) {
                try {
                    experienceModeService.count(run.getUserId(), experienceCategory);
                } catch (Exception e) {
                    log.warn("体验模式计数失败 runId={} step={}: {}", runId, step.getStepKey(), e.getMessage());
                }
            }
            emitProgress(runId, step.getStepKey(), 100, result.getMessage() == null ? "完成" : result.getMessage());
            emitStep(run, step, steps.size());
        }

        WorkflowRun latest = runMapper.selectById(runId);
        boolean wasCancelled = cancelled.get() || (latest != null && Integer.valueOf(1).equals(latest.getCancelRequested()));
        List<WorkflowArtifact> allArtifacts = artifactService.list(runId);
        List<WorkflowStepRun> finalSteps = stepMapper.selectList(new LambdaQueryWrapper<WorkflowStepRun>()
                .eq(WorkflowStepRun::getRunId, runId));
        int finalFailed = 0;
        int finalSuccess = 0;
        int finalPoints = 0;
        for (WorkflowStepRun item : finalSteps) {
            if (item.getPointsCost() != null) {
                finalPoints += item.getPointsCost();
            }
            if ("failed".equals(item.getStatus())) {
                finalFailed++;
            } else if ("success".equals(item.getStatus())) {
                finalSuccess++;
            }
        }
        String finalStatus;
        if (wasCancelled) {
            finalStatus = "cancelled";
        } else if (finalFailed > 0) {
            finalStatus = allArtifacts.isEmpty() ? "failed" : "partial_success";
        } else {
            finalStatus = "success";
        }
        finishRun(run, finalStatus, finalPoints, finalFailed, finalSuccess, steps.size());
    }

    private void finishRun(WorkflowRun run, String status, int totalPoints, int failed,
                           int success, int totalSteps) {
        WorkflowRun update = new WorkflowRun();
        update.setId(run.getId());
        update.setStatus(status);
        update.setActualPoints(totalPoints);
        update.setCurrentStepKey(null);
        update.setFinishedAt(LocalDateTime.now());
        if ("failed".equals(status)) {
            update.setErrorCode("RUN_FAILED");
            update.setErrorMsg("工作流执行失败");
        }
        runMapper.updateById(update);

        if (run.getParentTaskId() != null) {
            if ("failed".equals(status) || "cancelled".equals(status)) {
                genTaskService.markFailed(run.getParentTaskId(),
                        "cancelled".equals(status) ? "用户取消" : "工作流执行失败");
            } else {
                genTaskService.markSuccess(run.getParentTaskId(), generateResult(artifactService.list(run.getId())));
            }
        }
        long durationMs = run.getStartedAt() == null ? 0
                : Duration.between(run.getStartedAt(), LocalDateTime.now()).toMillis();
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("runId", run.getId());
        payload.put("status", status);
        payload.put("actualPoints", totalPoints);
        payload.put("durationMs", durationMs);
        payload.put("steps", totalSteps);
        payload.put("failedSteps", failed);
        payload.put("successSteps", success);
        eventService.publish(run.getId(), "done", payload);
        eventService.complete(run.getId());
        notifyRunResult(run, status, success, totalPoints);
        log.info("工作流结束 runId={} status={} points={} failed={}", run.getId(), status, totalPoints, failed);
    }

    private void notifyRunResult(WorkflowRun run, String status, int success, int points) {
        try {
            if ("success".equals(status) || "partial_success".equals(status)) {
                int artifactCount = artifactService.list(run.getId()).size();
                notificationService.notifyWithBiz(run.getUserId(), "workflow", "工作流已完成",
                        run.getTitle() + " 已完成，共 " + success + " 个步骤、" + artifactCount
                                + " 个产物，消耗 " + points + " 积分",
                        "workflow_run", run.getId(), false);
            } else {
                notificationService.notifyWithBiz(run.getUserId(), "workflow", "工作流未完成",
                        run.getTitle() + " 状态：" + status,
                        "workflow_run", run.getId(), false);
            }
        } catch (Exception e) {
            log.warn("写入工作流通知失败 runId={}: {}", run.getId(), e.getMessage());
        }
    }

    private void failRun(Long runId, String message) {
        WorkflowRun run = runMapper.selectById(runId);
        if (run == null) {
            return;
        }
        WorkflowRun update = new WorkflowRun();
        update.setId(runId);
        update.setStatus("failed");
        update.setErrorCode("RUN_ERROR");
        update.setErrorMsg(message);
        update.setFinishedAt(LocalDateTime.now());
        runMapper.updateById(update);
        if (run.getParentTaskId() != null) {
            genTaskService.markFailed(run.getParentTaskId(), message);
        }
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("runId", runId);
        payload.put("status", "failed");
        payload.put("message", message);
        eventService.publish(runId, "done", payload);
        eventService.complete(runId);
    }

    private CheckpointOutcome waitCheckpoint(WorkflowRun run, WorkflowStepRun step,
                                             WorkflowDefinition.StepDef stepDef) {
        WorkflowRun update = new WorkflowRun();
        update.setId(run.getId());
        update.setStatus("waiting_confirm");
        update.setCurrentStepKey(step.getStepKey());
        runMapper.updateById(update);
        CompletableFuture<String> future = new CompletableFuture<>();
        checkpoints.put(run.getId(), future);
        String defaultAction = String.valueOf(stepDef.getParams()
                .getOrDefault("checkpointDefault", "confirm"));
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("stepKey", step.getStepKey());
        payload.put("name", step.getName());
        payload.put("actions", List.of("confirm", "modify", "skip", "cancel"));
        payload.put("defaultAction", defaultAction);
        payload.put("expiresInSeconds", 300);
        payload.put("expiresAt", System.currentTimeMillis() + 300_000L);
        eventService.publish(run.getId(), "action_required", payload);
        try {
            return new CheckpointOutcome(future.get(300, TimeUnit.SECONDS), false);
        } catch (Exception e) {
            return new CheckpointOutcome(defaultAction, true);
        } finally {
            checkpoints.remove(run.getId());
            WorkflowRun resume = new WorkflowRun();
            resume.setId(run.getId());
            resume.setStatus("running");
            runMapper.updateById(resume);
        }
    }

    private void refreshStepOutputs(Long runId, Map<String, Map<String, Object>> stepOutputs) {
        List<WorkflowStepRun> latest = stepMapper.selectList(new LambdaQueryWrapper<WorkflowStepRun>()
                .eq(WorkflowStepRun::getRunId, runId)
                .eq(WorkflowStepRun::getStatus, "success"));
        for (WorkflowStepRun item : latest) {
            if (StringUtils.hasText(item.getOutputJson())) {
                try {
                    stepOutputs.put(item.getStepKey(), map(JSONUtil.parseObj(item.getOutputJson())));
                } catch (Exception ignored) {
                    /* 忽略损坏输出 */
                }
            }
        }
    }

    private WorkflowDefinition definition(WorkflowRun run) {
        if (StringUtils.hasText(run.getDefinitionJson())) {
            try {
                WorkflowDefinition snapshot = JSONUtil.toBean(run.getDefinitionJson(), WorkflowDefinition.class);
                if (snapshot != null && snapshot.getSteps() != null && !snapshot.getSteps().isEmpty()) {
                    return snapshot;
                }
            } catch (Exception e) {
                log.warn("解析工作流定义快照失败 runId={}: {}", run.getId(), e.getMessage());
            }
        }
        return registry.get(run.getWorkflowCode());
    }

    private record CheckpointOutcome(String action, boolean timedOut) {
    }

    private Long createStepTask(WorkflowRun run, WorkflowDefinition.StepDef stepDef) {
        Long parentTaskId = run.getParentTaskId();
        if (parentTaskId == null) {
            parentTaskId = genTaskService.createTask(run.getUserId(), "workflow_agent", "workflow_run",
                    "workflow:agent", run.getTitle(), platform(run.getWorkflowCode()), null);
            WorkflowRun update = new WorkflowRun();
            update.setId(run.getId());
            update.setParentTaskId(parentTaskId);
            runMapper.updateById(update);
            run.setParentTaskId(parentTaskId);
        }
        return genTaskService.createSubTask(run.getUserId(), "workflow_agent",
                "workflow_" + stepDef.getType().toLowerCase(), platform(run.getWorkflowCode()),
                parentTaskId, stepDef.getName(), null);
    }

    private void updateCurrentStep(Long runId, String stepKey) {
        WorkflowRun update = new WorkflowRun();
        update.setId(runId);
        update.setCurrentStepKey(stepKey);
        runMapper.updateById(update);
    }

    private void markStep(WorkflowStepRun step, String status, String errorCode,
                          String errorMsg, Long taskId) {
        WorkflowStepRun update = new WorkflowStepRun();
        update.setId(step.getId());
        update.setStatus(status);
        update.setErrorCode(errorCode);
        update.setErrorMsg(errorMsg);
        if (step.getOutputJson() != null) {
            update.setOutputJson(step.getOutputJson());
        }
        if (step.getPointsCost() != null) {
            update.setPointsCost(step.getPointsCost());
        }
        if (taskId != null) {
            update.setTaskId(taskId);
        }
        if ("running".equals(status)) {
            update.setStartedAt(LocalDateTime.now());
            update.setAttempts(step.getAttempts() == null ? 1 : step.getAttempts() + 1);
        }
        if ("success".equals(status)) {
            update.setAttempts(0);
        }
        if (List.of("success", "failed", "skipped", "blocked", "cancelled").contains(status)) {
            update.setFinishedAt(LocalDateTime.now());
        }
        stepMapper.updateById(update);
        step.setStatus(status);
        if (errorCode != null) {
            step.setErrorCode(errorCode);
        }
        if (errorMsg != null) {
            step.setErrorMsg(errorMsg);
        }
        if (taskId != null) {
            step.setTaskId(taskId);
        }
    }

    private boolean dependenciesSatisfied(WorkflowDefinition definition,
                                          WorkflowDefinition.StepDef stepDef,
                                          List<WorkflowStepRun> steps) {
        if (stepDef.getDependsOn() == null || stepDef.getDependsOn().isEmpty()) {
            return true;
        }
        for (String dependency : stepDef.getDependsOn()) {
            WorkflowStepRun dep = steps.stream()
                    .filter(item -> dependency.equals(item.getStepKey()))
                    .findFirst().orElse(null);
            if (dep == null) {
                return false;
            }
            if ("success".equals(dep.getStatus())) {
                continue;
            }
            // 可选步骤被关闭时允许下游继续；非可选步骤被跳过（如检查点跳过视频）则下游阻塞
            if ("skipped".equals(dep.getStatus())) {
                WorkflowDefinition.StepDef depDef = findStep(definition, dependency);
                if (depDef != null && depDef.isOptional()) {
                    continue;
                }
            }
            return false;
        }
        return true;
    }

    private boolean optionalEnabled(WorkflowDefinition.StepDef step, Map<String, Object> options) {
        Map<String, Object> optionalSteps = map(options.get("optionalSteps"));
        if (optionalSteps.containsKey(step.getKey())) {
            return WorkflowTemplateRenderer.boolValue(optionalSteps.get(step.getKey()), step.isDefaultEnabled());
        }
        return step.isDefaultEnabled();
    }

    private String quality(Map<String, Object> options) {
        Object value = options.get("quality");
        return value == null ? "standard" : String.valueOf(value);
    }

    /**
     * 体验模式按步骤类型分别计数：文本、图片、视频。
     */
    private String experienceCategory(String stepType) {
        if (stepType == null) {
            return null;
        }
        return switch (stepType) {
            case "TEXT_GENERATE", "VIDEO_SCRIPT", "AUDIT" -> ExperienceModeService.CATEGORY_TEXT;
            case "IMAGE_GENERATE" -> ExperienceModeService.CATEGORY_IMAGE;
            case "VIDEO_GENERATE" -> ExperienceModeService.CATEGORY_VIDEO;
            default -> null;
        };
    }

    private WorkflowDefinition.StepDef findStep(WorkflowDefinition definition, String stepKey) {
        for (WorkflowDefinition.StepDef step : definition.getSteps()) {
            if (step.getKey().equals(stepKey)) {
                return step;
            }
        }
        return null;
    }

    private void emitRun(WorkflowRun run, int totalSteps) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("runId", run.getId());
        payload.put("runNo", run.getRunNo());
        payload.put("workflowCode", run.getWorkflowCode());
        payload.put("title", run.getTitle());
        payload.put("status", "running");
        payload.put("totalSteps", totalSteps);
        payload.put("estimatedPoints", run.getEstimatedPoints());
        eventService.publish(run.getId(), "run", payload);
    }

    private void emitStep(WorkflowRun run, WorkflowStepRun step, int totalSteps) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("stepKey", step.getStepKey());
        payload.put("name", step.getName());
        payload.put("stepType", step.getStepType());
        payload.put("status", step.getStatus());
        payload.put("seq", step.getSeq());
        payload.put("total", totalSteps);
        payload.put("pointsCost", step.getPointsCost());
        if (step.getErrorMsg() != null) {
            payload.put("message", step.getErrorMsg());
        }
        eventService.publish(run.getId(), "step", payload);
    }

    private void emitProgress(Long runId, String stepKey, int percent, String message) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("stepKey", stepKey);
        payload.put("percent", percent);
        payload.put("message", message);
        eventService.publish(runId, "progress", payload);
    }

    private void emitError(Long runId, String stepKey, String code, String message, boolean retryable) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("stepKey", stepKey);
        payload.put("code", code);
        payload.put("message", message);
        payload.put("retryable", retryable);
        eventService.publish(runId, "error", payload);
    }

    private GenerateResult generateResult(List<WorkflowArtifact> artifacts) {
        StringBuilder content = new StringBuilder();
        List<String> images = new ArrayList<>();
        String videoUrl = null;
        String coverUrl = null;
        String audioUrl = null;
        if (artifacts != null) {
            for (WorkflowArtifact artifact : artifacts) {
                if ("text".equals(artifact.getArtifactType()) && StringUtils.hasText(artifact.getContent())) {
                    if (content.length() > 0) {
                        content.append("\n\n---\n\n");
                    }
                    content.append(artifact.getContent());
                } else if ("image".equals(artifact.getArtifactType()) && StringUtils.hasText(artifact.getUrl())) {
                    images.add(artifact.getUrl());
                } else if ("video".equals(artifact.getArtifactType()) && videoUrl == null
                        && StringUtils.hasText(artifact.getUrl())) {
                    videoUrl = artifact.getUrl();
                    coverUrl = artifact.getCoverUrl();
                } else if ("audio".equals(artifact.getArtifactType()) && audioUrl == null
                        && StringUtils.hasText(artifact.getUrl())) {
                    audioUrl = artifact.getUrl();
                }
            }
        }
        GenerateResult result = new GenerateResult();
        result.setContent(content.length() == 0 ? null : content.toString());
        result.setImageUrls(images);
        result.setVideoUrl(videoUrl);
        result.setCoverUrl(coverUrl);
        result.setAudioUrl(audioUrl);
        return result;
    }

    private String platform(String workflowCode) {
        return switch (workflowCode) {
            case "xhs_note_pack" -> "小红书";
            case "douyin_product_video" -> "抖音";
            case "wechat_article_pack" -> "微信公众号";
            default -> "一站式工作流";
        };
    }

    private Map<String, Object> parsePayload(String json) {
        if (!StringUtils.hasText(json)) {
            return Map.of();
        }
        try {
            JSONObject obj = JSONUtil.parseObj(json);
            return obj;
        } catch (Exception e) {
            return Map.of();
        }
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> map(Object value) {
        if (value instanceof Map<?, ?> source) {
            Map<String, Object> result = new LinkedHashMap<>();
            for (Map.Entry<?, ?> entry : source.entrySet()) {
                result.put(String.valueOf(entry.getKey()), entry.getValue());
            }
            return result;
        }
        return new LinkedHashMap<>();
    }

    private boolean boolOption(Object value, boolean fallback) {
        return WorkflowTemplateRenderer.boolValue(value, fallback);
    }

    private void sleep(long ms) {
        try {
            Thread.sleep(ms);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
