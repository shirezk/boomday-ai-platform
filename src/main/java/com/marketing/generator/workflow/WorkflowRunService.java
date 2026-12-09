package com.marketing.generator.workflow;

import cn.hutool.json.JSONObject;
import cn.hutool.json.JSONUtil;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.marketing.generator.common.BusinessException;
import com.marketing.generator.dto.publish.CreatePublishDTO;
import com.marketing.generator.entity.WorkflowArtifact;
import com.marketing.generator.entity.WorkflowRun;
import com.marketing.generator.entity.WorkflowStepRun;
import com.marketing.generator.entity.WorkflowTemplate;
import com.marketing.generator.mapper.WorkflowArtifactMapper;
import com.marketing.generator.mapper.WorkflowRunEventMapper;
import com.marketing.generator.mapper.WorkflowRunMapper;
import com.marketing.generator.mapper.WorkflowStepRunMapper;
import com.marketing.generator.mapper.WorkflowTemplateMapper;
import com.marketing.generator.service.FeaturePointsService;
import com.marketing.generator.service.GenTaskService;
import com.marketing.generator.service.MediaAssetService;
import com.marketing.generator.service.MembershipBenefitService;
import com.marketing.generator.service.PublishService;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.util.StringUtils;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ThreadLocalRandom;

/**
 * 工作流运行编排：目录、创建、查询、动作、产物、发布与复用。
 */
@Service
public class WorkflowRunService {

    private static final DateTimeFormatter RUN_NO_FMT = DateTimeFormatter.ofPattern("yyyyMMddHHmmss");
    private static final List<String> RUNNING_STATUS = List.of("queued", "running", "waiting_confirm");

    private final WorkflowTemplateRegistry registry;
    private final WorkflowQuoteService quoteService;
    private final WorkflowEngine engine;
    private final WorkflowArtifactService artifactService;
    private final WorkflowArtifactRegenService regenService;
    private final WorkflowEventService eventService;
    private final WorkflowRunMapper runMapper;
    private final WorkflowStepRunMapper stepMapper;
    private final WorkflowArtifactMapper artifactMapper;
    private final WorkflowRunEventMapper eventMapper;
    private final GenTaskService genTaskService;
    private final FeaturePointsService featurePointsService;
    private final PublishService publishService;
    private final MediaAssetService mediaAssetService;
    private final MembershipBenefitService membershipBenefitService;
    private final WorkflowTemplateMapper workflowTemplateMapper;

    @Value("${app.workflow.daily-run-limit:30}")
    private int dailyRunLimit;

    @Value("${app.workflow.global-running-limit:50}")
    private int globalRunningLimit;

    @Value("${app.workflow.max-steps:20}")
    private int maxSteps;

    @Value("${app.workflow.max-points:2000}")
    private int maxPoints;

    public WorkflowRunService(WorkflowTemplateRegistry registry,
                              WorkflowQuoteService quoteService,
                              WorkflowEngine engine,
                              WorkflowArtifactService artifactService,
                              WorkflowArtifactRegenService regenService,
                              WorkflowEventService eventService,
                              WorkflowRunMapper runMapper,
                              WorkflowStepRunMapper stepMapper,
                              WorkflowArtifactMapper artifactMapper,
                              WorkflowRunEventMapper eventMapper,
                              GenTaskService genTaskService,
                              FeaturePointsService featurePointsService,
                              PublishService publishService,
                              MediaAssetService mediaAssetService,
                              MembershipBenefitService membershipBenefitService,
                              WorkflowTemplateMapper workflowTemplateMapper) {
        this.registry = registry;
        this.quoteService = quoteService;
        this.engine = engine;
        this.artifactService = artifactService;
        this.regenService = regenService;
        this.eventService = eventService;
        this.runMapper = runMapper;
        this.stepMapper = stepMapper;
        this.artifactMapper = artifactMapper;
        this.eventMapper = eventMapper;
        this.genTaskService = genTaskService;
        this.featurePointsService = featurePointsService;
        this.publishService = publishService;
        this.mediaAssetService = mediaAssetService;
        this.membershipBenefitService = membershipBenefitService;
        this.workflowTemplateMapper = workflowTemplateMapper;
    }

    public List<WorkflowDtos.CatalogItem> catalog(Long userId) {
        List<WorkflowDtos.CatalogItem> result = new ArrayList<>();
        for (WorkflowTemplateRegistry.ManagedTemplate managed : registry.activeTemplates()) {
            WorkflowDefinition definition = managed.getDefinition();
            if (!registry.visibleTo(definition.getCode(), userId, null, null)) {
                continue;
            }
            WorkflowDtos.CatalogItem item = new WorkflowDtos.CatalogItem();
            item.setCode(definition.getCode());
            item.setName(definition.getName());
            item.setCategory(definition.getCategory());
            item.setGoal(definition.getGoal());
            item.setDescription(definition.getDescription());
            item.setEstimatedSeconds(definition.getEstimatedSeconds());
            item.setEstimatedPoints(quoteService.estimatePoints(definition));
            item.setRequiredPermissions(requiredPermissionsOf(definition));
            item.setBadge(badgeOf(definition));
            item.getPlatforms().addAll(platformsOf(definition));
            for (WorkflowDefinition.StepDef step : definition.getSteps()) {
                for (WorkflowDefinition.OutputDef output : step.getOutputs()) {
                    if (!item.getOutputTypes().contains(output.getType())) {
                        item.getOutputTypes().add(output.getType());
                    }
                }
            }
            for (WorkflowDefinition.FieldDef field : definition.getInputSchema()) {
                if (field.isRequired()) {
                    item.getRequiredMaterials().add(field.getLabel());
                }
            }
            result.add(item);
        }
        return result;
    }

    public WorkflowDefinition detail(String code) {
        return detail(code, null);
    }

    public WorkflowDefinition detail(String code, Long userId) {
        String status = registry.status(code);
        if (status == null) {
            throw new BusinessException(404, "工作流不存在");
        }
        if ("offline".equals(status)) {
            throw new BusinessException(410, "工作流已下线");
        }
        if (!registry.visibleTo(code, userId, null, null)) {
            throw new BusinessException(404, "工作流不存在");
        }
        WorkflowDefinition definition = registry.get(code);
        if (definition == null) {
            throw new BusinessException(410, "工作流当前不可用");
        }
        return definition;
    }

    public WorkflowDtos.QuoteVO quote(Long userId, WorkflowDtos.QuoteRequest request) {
        WorkflowDefinition definition = detail(request.getWorkflowCode(), userId);
        return quoteService.quote(userId, definition,
                request.getInput() == null ? Map.of() : request.getInput(),
                request.getOptions() == null ? Map.of() : request.getOptions());
    }

    @Transactional
    public WorkflowDtos.CreateRunVO createRun(Long userId, WorkflowDtos.CreateRunRequest request) {
        if (!featurePointsService.isFeatureEnabled("workflow:agent")) {
            throw new BusinessException(403, "一站式工作流暂未开放");
        }
        if (!membershipBenefitService.checkFeaturePermission(userId, "workflow:agent")) {
            throw new BusinessException(403, "当前会员等级不支持一站式工作流，请升级会员");
        }
        WorkflowDefinition definition = detail(request.getWorkflowCode(), userId);
        Map<String, Object> input = request.getInput() == null ? Map.of() : request.getInput();
        Map<String, Object> options = request.getOptions() == null ? Map.of() : request.getOptions();
        validateInput(definition, input);
        if (StringUtils.hasText(request.getIdempotencyKey())) {
            WorkflowRun existing = runMapper.selectOne(new LambdaQueryWrapper<WorkflowRun>()
                    .eq(WorkflowRun::getUserId, userId)
                    .eq(WorkflowRun::getIdempotencyKey, request.getIdempotencyKey())
                    .last("LIMIT 1"));
            if (existing != null) {
                return createRunVO(existing);
            }
        }
        if (definition.getSteps().size() > maxSteps) {
            throw new BusinessException(400, "工作流步骤超过上限 " + maxSteps + " 个");
        }
        validateRequiredFeatures(definition);
        Long active = runMapper.selectCount(new LambdaQueryWrapper<WorkflowRun>()
                .eq(WorkflowRun::getUserId, userId)
                .in(WorkflowRun::getStatus, RUNNING_STATUS));
        if (active != null && active > 0) {
            throw new BusinessException(429, "已有运行中的工作流，请完成后再试");
        }
        Long todayCount = runMapper.selectCount(new LambdaQueryWrapper<WorkflowRun>()
                .eq(WorkflowRun::getUserId, userId)
                .ge(WorkflowRun::getCreatedAt, LocalDate.now().atStartOfDay()));
        if (todayCount != null && todayCount >= dailyRunLimit) {
            throw new BusinessException(429, "今日工作流运行次数已达上限（" + dailyRunLimit + " 次）");
        }
        Long globalRunning = runMapper.selectCount(new LambdaQueryWrapper<WorkflowRun>()
                .in(WorkflowRun::getStatus, RUNNING_STATUS));
        if (globalRunning != null && globalRunning >= globalRunningLimit) {
            throw new BusinessException(429, "当前工作流运行任务较多，请稍后再试");
        }
        WorkflowDtos.QuoteVO quote = quoteService.quote(userId, definition, input, options);
        for (WorkflowDtos.StepQuote item : quote.getBreakdown()) {
            if (item.isEnabled() && !item.isPermitted()) {
                throw new BusinessException(403, item.getName() + " 需要更高会员等级，暂时无法运行该工作流");
            }
            if (item.isEnabled() && !item.isAvailable()) {
                throw new BusinessException(400, item.getName() + " 所需模型暂不可用，暂时无法运行该工作流");
            }
        }
        if (!quote.isSufficient()) {
            throw new BusinessException(400, "积分不足，还差 " + (quote.getEstimatedPoints() - quote.getBalance()) + " 积分");
        }
        if (quote.getEstimatedPoints() > maxPoints && !boolValue(options.get("confirmHighPoints"))) {
            throw new BusinessException(400, "本次运行预计消耗 " + quote.getEstimatedPoints()
                    + " 积分，超过单次上限 " + maxPoints + "，请确认后重试");
        }

        String title = title(definition, input);
        if (title.length() > 120) {
            title = title.substring(0, 120);
        }
        Long parentTaskId = genTaskService.createTask(userId, "workflow_agent", "workflow_run",
                "workflow:agent", title, platform(definition.getCode()), null);

        WorkflowTemplateRegistry.ManagedTemplate managed = registry.meta(definition.getCode());
        WorkflowRun run = new WorkflowRun();
        run.setRunNo("WF" + LocalDateTime.now().format(RUN_NO_FMT)
                + String.format("%04d", ThreadLocalRandom.current().nextInt(10000)));
        run.setUserId(userId);
        run.setWorkflowCode(definition.getCode());
        run.setDefinitionJson(JSONUtil.toJsonStr(definition));
        run.setTemplateVersion(managed == null ? 1 : managed.getVersion());
        run.setTitle(title);
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("input", input);
        payload.put("options", options);
        run.setInputJson(JSONUtil.toJsonStr(payload));
        run.setStatus("queued");
        run.setEstimatedPoints(quote.getEstimatedPoints());
        run.setActualPoints(0);
        run.setParentTaskId(parentTaskId);
        run.setIdempotencyKey(request.getIdempotencyKey());
        run.setCancelRequested(0);
        run.setCreatedAt(LocalDateTime.now());
        run.setUpdatedAt(LocalDateTime.now());
        runMapper.insert(run);

        int seq = 1;
        for (WorkflowDefinition.StepDef stepDef : definition.getSteps()) {
            WorkflowStepRun step = new WorkflowStepRun();
            step.setRunId(run.getId());
            step.setStepKey(stepDef.getKey());
            step.setStepType(stepDef.getType());
            step.setName(stepDef.getName());
            step.setSeq(seq++);
            step.setStatus("pending");
            step.setOptional(stepDef.isOptional() ? 1 : 0);
            step.setDependsOn(stepDef.getDependsOn() == null || stepDef.getDependsOn().isEmpty()
                    ? null : String.join(",", stepDef.getDependsOn()));
            step.setAttempts(0);
            step.setPointsCost(0);
            stepMapper.insert(step);
        }
        submitAfterCommit(run.getId());
        return createRunVO(run);
    }

    /**
     * 提交执行：避免在事务提交前异步读取不到运行记录，导致任务一直停留在排队中。
     */
    private void submitAfterCommit(Long runId) {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    engine.submit(runId);
                }
            });
        } else {
            engine.submit(runId);
        }
    }

    public Page<WorkflowDtos.RunVO> list(Long userId, int page, int size,
                                         String status, String workflowCode, String keyword,
                                         String startDate, String endDate) {
        Page<WorkflowRun> pageRequest = new Page<>(Math.max(1, page), Math.min(50, Math.max(1, size)));
        LambdaQueryWrapper<WorkflowRun> wrapper = new LambdaQueryWrapper<WorkflowRun>()
                .eq(WorkflowRun::getUserId, userId);
        if (StringUtils.hasText(status)) {
            wrapper.eq(WorkflowRun::getStatus, status.trim());
        }
        if (StringUtils.hasText(workflowCode)) {
            wrapper.eq(WorkflowRun::getWorkflowCode, workflowCode.trim());
        }
        if (StringUtils.hasText(keyword)) {
            String kw = keyword.trim();
            wrapper.and(w -> w.like(WorkflowRun::getTitle, kw).or().like(WorkflowRun::getRunNo, kw));
        }
        if (StringUtils.hasText(startDate)) {
            wrapper.ge(WorkflowRun::getCreatedAt, LocalDate.parse(startDate).atStartOfDay());
        }
        if (StringUtils.hasText(endDate)) {
            wrapper.lt(WorkflowRun::getCreatedAt, LocalDate.parse(endDate).plusDays(1).atStartOfDay());
        }
        wrapper.orderByDesc(WorkflowRun::getId);
        Page<WorkflowRun> runs = runMapper.selectPage(pageRequest, wrapper);
        Page<WorkflowDtos.RunVO> result = new Page<>(runs.getCurrent(), runs.getSize(), runs.getTotal());
        List<WorkflowDtos.RunVO> records = new ArrayList<>();
        for (WorkflowRun run : runs.getRecords()) {
            records.add(toRunVO(run, false));
        }
        result.setRecords(records);
        return result;
    }

    public WorkflowDtos.RunVO detail(Long runId, Long userId) {
        WorkflowRun run = requireOwned(runId, userId);
        return toRunVO(run, true);
    }

    /**
     * 某个运行的输入快照，用于“再来一版”。
     */
    public Map<String, Object> runInput(Long runId, Long userId) {
        WorkflowRun run = requireOwned(runId, userId);
        if (!StringUtils.hasText(run.getInputJson())) {
            return Map.of("runId", runId);
        }
        try {
            JSONObject json = JSONUtil.parseObj(run.getInputJson());
            Map<String, Object> result = new LinkedHashMap<>();
            result.put("runId", runId);
            result.put("workflowCode", run.getWorkflowCode());
            result.put("input", json.get("input"));
            result.put("options", json.get("options"));
            return result;
        } catch (Exception e) {
            return Map.of("runId", runId);
        }
    }

    /**
     * 最近一次同模板输入，用于 Brief 页“带入上次输入”。
     */
    public Map<String, Object> latestInput(Long userId, String workflowCode) {
        WorkflowRun run = runMapper.selectOne(new LambdaQueryWrapper<WorkflowRun>()
                .eq(WorkflowRun::getUserId, userId)
                .eq(WorkflowRun::getWorkflowCode, workflowCode)
                .orderByDesc(WorkflowRun::getId)
                .last("LIMIT 1"));
        if (run == null || !StringUtils.hasText(run.getInputJson())) {
            return Map.of();
        }
        try {
            JSONObject json = JSONUtil.parseObj(run.getInputJson());
            Map<String, Object> result = new LinkedHashMap<>();
            result.put("runId", run.getId());
            result.put("input", json.get("input"));
            result.put("options", json.get("options"));
            return result;
        } catch (Exception e) {
            return Map.of();
        }
    }

    public void action(Long runId, Long userId, WorkflowDtos.ActionRequest request) {
        WorkflowRun run = requireOwned(runId, userId);
        String action = request.getAction();
        if ("cancel".equals(action)) {
            engine.cancel(runId);
            return;
        }
        if ("confirm".equals(action) || "skip".equals(action)) {
            engine.confirmCheckpoint(runId, action);
            return;
        }
        if ("modify".equals(action)) {
            Map<String, Object> args = request.getArgs() == null ? Map.of() : request.getArgs();
            updateStepOutput(run, request.getStepKey(), args);
            engine.confirmCheckpoint(runId, "confirm");
            return;
        }
        if ("retry_step".equals(action)) {
            WorkflowStepRun step = findStep(runId, request.getStepKey());
            if (step == null) {
                throw new BusinessException(404, "步骤不存在");
            }
            if (RUNNING_STATUS.contains(run.getStatus())) {
                throw new BusinessException(400, "运行中不能重试，请先取消");
            }
            Map<String, Object> args = request.getArgs() == null ? Map.of() : request.getArgs();
            resetFailedSteps(runId, step.getStepKey(), boolValue(args.get("force")));
            return;
        }
        if ("retry_all".equals(action)) {
            if (RUNNING_STATUS.contains(run.getStatus())) {
                throw new BusinessException(400, "运行中不能重试，请先取消");
            }
            resetFailedSteps(runId, null, true);
            return;
        }
        throw new BusinessException(400, "不支持的操作: " + action);
    }

    /**
     * 检查点修改脚本：更新步骤输出与产物版本，随后继续运行。
     */
    private void updateStepOutput(WorkflowRun run, String stepKey, Map<String, Object> args) {
        WorkflowStepRun step = findStep(run.getId(), stepKey);
        if (step == null || !"success".equals(step.getStatus())) {
            throw new BusinessException(400, "只能修改已成功步骤的内容");
        }
        Map<String, Object> safeArgs = args == null ? Map.of() : args;
        String content = String.valueOf(safeArgs.getOrDefault("content", ""));
        if (!StringUtils.hasText(content)) {
            throw new BusinessException(400, "修改内容不能为空");
        }
        String key = safeArgs.get("key") == null ? defaultOutputKey(step) : String.valueOf(safeArgs.get("key"));
        Map<String, Object> output = new LinkedHashMap<>();
        if (StringUtils.hasText(step.getOutputJson())) {
            try {
                JSONObject json = JSONUtil.parseObj(step.getOutputJson());
                for (String name : json.keySet()) {
                    output.put(name, json.get(name));
                }
            } catch (Exception ignored) {
                /* 输出损坏时仅保留修改字段 */
            }
        }
        output.put(key, content);
        WorkflowStepRun update = new WorkflowStepRun();
        update.setId(step.getId());
        update.setOutputJson(JSONUtil.toJsonStr(output));
        stepMapper.updateById(update);

        List<WorkflowArtifact> artifacts = artifactService.listByStep(step.getId());
        WorkflowArtifact target = null;
        for (WorkflowArtifact artifact : artifacts) {
            if ("text".equals(artifact.getArtifactType())) {
                target = artifact;
                break;
            }
        }
        if (target != null) {
            WorkflowArtifact saved = artifactService.newVersion(target, content, null, null,
                    "text/markdown", null);
            eventService.publish(run.getId(), "artifact", artifactService.toVO(saved));
        } else {
            List<WorkflowArtifact> saved = artifactService.saveAll(run.getId(), step.getId(),
                    List.of(WorkflowArtifactDraft.text(step.getName(), content)));
            for (WorkflowArtifact artifact : saved) {
                eventService.publish(run.getId(), "artifact", artifactService.toVO(artifact));
            }
        }
    }

    @Transactional
    public WorkflowDtos.ArtifactVO regenerateArtifact(Long runId, Long artifactId, Long userId) {
        WorkflowRun run = requireOwned(runId, userId);
        WorkflowArtifact artifact = artifactService.get(artifactId);
        if (artifact == null || !runId.equals(artifact.getRunId())
                || "superseded".equals(artifact.getStatus())) {
            throw new BusinessException(404, "产物不存在");
        }
        if (RUNNING_STATUS.contains(run.getStatus())) {
            throw new BusinessException(400, "运行中不能重新生成单个产物");
        }
        if (regenService.supports(artifact)) {
            regenService.submit(run, artifact);
            WorkflowDtos.ArtifactVO vo = new WorkflowDtos.ArtifactVO();
            vo.setId(artifactId);
            vo.setStatus("regenerating");
            vo.setMeta(Map.of("runId", runId, "message", "已提交重新生成"));
            return vo;
        }
        WorkflowStepRun step = artifact.getStepId() == null ? null : stepMapper.selectById(artifact.getStepId());
        if (step == null) {
            throw new BusinessException(400, "产物缺少步骤信息，无法重生成");
        }
        resetStepForRetry(runId, step);
        WorkflowDtos.ArtifactVO vo = new WorkflowDtos.ArtifactVO();
        vo.setId(artifactId);
        vo.setStatus("regenerating");
        vo.setMeta(Map.of("runId", runId, "message", "已提交重新生成（整步）"));
        return vo;
    }

    public WorkflowDtos.ArtifactVO updateArtifactContent(Long runId, Long artifactId,
                                                         Long userId, String content) {
        requireOwned(runId, userId);
        WorkflowArtifact artifact = artifactService.get(artifactId);
        if (artifact == null || !runId.equals(artifact.getRunId())) {
            throw new BusinessException(404, "产物不存在");
        }
        if (!"text".equals(artifact.getArtifactType())) {
            throw new BusinessException(400, "只有文本产物支持编辑");
        }
        if (!StringUtils.hasText(content)) {
            throw new BusinessException(400, "内容不能为空");
        }
        WorkflowArtifact saved = artifactService.newVersion(artifact, content, null, null,
                "text/markdown", null);
        eventService.publish(runId, "artifact", artifactService.toVO(saved));
        return artifactService.toVO(saved);
    }

    public List<WorkflowDtos.ArtifactVO> artifactVersions(Long runId, Long artifactId, Long userId) {
        requireOwned(runId, userId);
        List<WorkflowDtos.ArtifactVO> result = new ArrayList<>();
        for (WorkflowArtifact artifact : artifactService.listVersions(runId, artifactId)) {
            result.add(artifactService.toVO(artifact));
        }
        return result;
    }

    public WorkflowDtos.ArtifactVO restoreArtifactVersion(Long runId, Long artifactId,
                                                          Long versionId, Long userId) {
        requireOwned(runId, userId);
        WorkflowArtifact base = artifactService.get(artifactId);
        WorkflowArtifact source = artifactService.get(versionId);
        if (base == null || source == null || !runId.equals(base.getRunId())
                || !runId.equals(source.getRunId())) {
            throw new BusinessException(404, "产物版本不存在");
        }
        WorkflowArtifact saved = artifactService.newVersion(base, source.getContent(), source.getUrl(),
                source.getCoverUrl(), source.getMimeType(), null);
        eventService.publish(runId, "artifact", artifactService.toVO(saved));
        return artifactService.toVO(saved);
    }

    public void favoriteArtifact(Long runId, Long artifactId, Long userId) {
        requireOwned(runId, userId);
        WorkflowArtifact artifact = artifactService.get(artifactId);
        if (artifact == null || !runId.equals(artifact.getRunId())) {
            throw new BusinessException(404, "产物不存在");
        }
        if (!List.of("image", "video", "audio").contains(artifact.getArtifactType())
                || !StringUtils.hasText(artifact.getUrl())) {
            throw new BusinessException(400, "只有图片、视频或音频产物可以收藏到资产中心");
        }
        mediaAssetService.registerWorkflowArtifact(userId, artifact.getArtifactType(),
                artifact.getId(), artifact.getVersion() == null ? 1 : artifact.getVersion(), artifact.getUrl());
    }

    public void setArtifactCover(Long runId, Long artifactId, Long userId) {
        WorkflowRun run = requireOwned(runId, userId);
        if (artifactId != null) {
            WorkflowArtifact artifact = artifactService.get(artifactId);
            if (artifact == null || !runId.equals(artifact.getRunId())
                    || "superseded".equals(artifact.getStatus())) {
                throw new BusinessException(404, "产物不存在");
            }
            if (!"image".equals(artifact.getArtifactType())) {
                throw new BusinessException(400, "只有图片产物可以设为封面");
            }
        }
        WorkflowRun update = new WorkflowRun();
        update.setId(run.getId());
        update.setCoverArtifactId(artifactId);
        runMapper.updateById(update);
    }

    public Long publish(Long runId, Long userId, Map<String, Object> args) {
        WorkflowRun run = requireOwned(runId, userId);
        List<WorkflowArtifact> artifacts = artifactService.list(runId);
        String title = stringArg(args, "title");
        if (!StringUtils.hasText(title)) {
            title = firstText(artifacts, run.getTitle());
        }
        String body = stringArg(args, "body");
        if (!StringUtils.hasText(body)) {
            body = joinText(artifacts);
        }
        List<String> mediaUrls = new ArrayList<>();
        Object mediaArg = args == null ? null : args.get("mediaUrls");
        if (mediaArg instanceof List<?> list) {
            for (Object item : list) {
                if (item != null && StringUtils.hasText(String.valueOf(item))) {
                    mediaUrls.add(String.valueOf(item));
                }
            }
        }
        if (mediaUrls.isEmpty()) {
            for (WorkflowArtifact artifact : artifacts) {
                if (List.of("image", "video").contains(artifact.getArtifactType())
                        && StringUtils.hasText(artifact.getUrl())) {
                    mediaUrls.add(artifact.getUrl());
                }
            }
        }
        coverFirst(mediaUrls, artifacts, run.getCoverArtifactId());
        List<String> platforms = new ArrayList<>();
        Object platformsObj = args == null ? null : args.get("platforms");
        if (platformsObj instanceof List<?> list) {
            for (Object item : list) {
                platforms.add(String.valueOf(item));
            }
        }
        if (platforms.isEmpty()) {
            platforms.add(defaultPlatform(run.getWorkflowCode()));
        }
        Map<String, Long> platformAccounts = new LinkedHashMap<>();
        Object accountsObj = args == null ? null : args.get("platformAccounts");
        if (accountsObj instanceof Map<?, ?> accounts) {
            for (Map.Entry<?, ?> entry : accounts.entrySet()) {
                if (entry.getValue() == null) {
                    continue;
                }
                try {
                    platformAccounts.put(String.valueOf(entry.getKey()),
                            Long.valueOf(String.valueOf(entry.getValue())));
                } catch (NumberFormatException ignored) {
                    /* 忽略非法账号ID */
                }
            }
        }
        CreatePublishDTO dto = new CreatePublishDTO();
        dto.setTitle(title);
        dto.setBody(body);
        dto.setPlatforms(platforms);
        dto.setMediaUrls(mediaUrls);
        dto.setPlatformAccounts(platformAccounts.isEmpty() ? null : platformAccounts);
        dto.setScheduledAt(parseDateTime(args == null ? null : args.get("scheduledAt")));
        dto.setGenTaskId(run.getParentTaskId());
        Long flowId = publishService.createPublish(dto, userId, run.getParentTaskId());
        if (flowId != null) {
            WorkflowRun update = new WorkflowRun();
            update.setId(run.getId());
            update.setPublishFlowId(flowId);
            runMapper.updateById(update);
        }
        return flowId;
    }

    /**
     * 把用户选定的封面图排到媒体列表第一位，保证发布平台取首图作为封面。
     */
    private void coverFirst(List<String> mediaUrls, List<WorkflowArtifact> artifacts, Long coverArtifactId) {
        if (coverArtifactId == null || mediaUrls.isEmpty()) {
            return;
        }
        for (WorkflowArtifact artifact : artifacts) {
            if (coverArtifactId.equals(artifact.getId()) && StringUtils.hasText(artifact.getUrl())) {
                mediaUrls.remove(artifact.getUrl());
                mediaUrls.add(0, artifact.getUrl());
                return;
            }
        }
    }

    public Object saveAsTemplate(Long runId, Long userId, String name, String description) {
        WorkflowRun run = requireOwned(runId, userId);
        WorkflowTemplate template = new WorkflowTemplate();
        template.setUserId(userId);
        template.setName(StringUtils.hasText(name) ? name : run.getTitle() + "工作流");
        template.setDescription(description);
        template.setModule("workflow_agent");
        template.setTaskType("workflow_run");
        template.setPlatform(platform(run.getWorkflowCode()));
        template.setSourceTaskId(run.getParentTaskId());
        Map<String, Object> params = new LinkedHashMap<>();
        params.put("workflowCode", run.getWorkflowCode());
        Map<String, Object> payload = new LinkedHashMap<>();
        if (StringUtils.hasText(run.getInputJson())) {
            try {
                JSONObject json = JSONUtil.parseObj(run.getInputJson());
                payload.put("input", json.get("input"));
                payload.put("options", json.get("options"));
            } catch (Exception ignored) {
                /* 输入损坏时保存空参数 */
            }
        }
        params.put("input", payload.getOrDefault("input", Map.of()));
        params.put("options", payload.getOrDefault("options", Map.of()));
        template.setParamsJson(JSONUtil.toJsonStr(params));
        template.setStatus(1);
        template.setCreatedAt(LocalDateTime.now());
        template.setUpdatedAt(LocalDateTime.now());
        workflowTemplateMapper.insert(template);
        return template;
    }

    @Transactional
    public void delete(Long runId, Long userId) {
        WorkflowRun run = requireOwned(runId, userId);
        if (RUNNING_STATUS.contains(run.getStatus())) {
            throw new BusinessException(400, "运行中的工作流不能删除，请先取消");
        }
        artifactMapper.delete(new LambdaQueryWrapper<WorkflowArtifact>()
                .eq(WorkflowArtifact::getRunId, runId));
        eventMapper.delete(new LambdaQueryWrapper<com.marketing.generator.entity.WorkflowRunEvent>()
                .eq(com.marketing.generator.entity.WorkflowRunEvent::getRunId, runId));
        stepMapper.delete(new LambdaQueryWrapper<WorkflowStepRun>().eq(WorkflowStepRun::getRunId, runId));
        runMapper.deleteById(run.getId());
    }

    private void resetFailedSteps(Long runId, String fromStepKey, boolean force) {
        List<WorkflowStepRun> steps = stepMapper.selectList(new LambdaQueryWrapper<WorkflowStepRun>()
                .eq(WorkflowStepRun::getRunId, runId)
                .orderByAsc(WorkflowStepRun::getSeq));
        Set<String> targets = new LinkedHashSet<>();
        if (fromStepKey == null) {
            for (WorkflowStepRun step : steps) {
                if ("failed".equals(step.getStatus()) || "blocked".equals(step.getStatus())) {
                    targets.add(step.getStepKey());
                }
            }
        } else {
            targets.add(fromStepKey);
            Set<String> changed = new LinkedHashSet<>(targets);
            boolean added = true;
            while (added) {
                added = false;
                for (WorkflowStepRun step : steps) {
                    if (targets.contains(step.getStepKey()) || step.getDependsOn() == null) {
                        continue;
                    }
                    for (String dependency : step.getDependsOn().split(",")) {
                        if (changed.contains(dependency.trim())) {
                            targets.add(step.getStepKey());
                            changed.add(step.getStepKey());
                            added = true;
                            break;
                        }
                    }
                }
            }
        }
        boolean any = false;
        for (WorkflowStepRun step : steps) {
            if (!targets.contains(step.getStepKey())) {
                continue;
            }
            WorkflowStepRun update = new WorkflowStepRun();
            update.setId(step.getId());
            update.setStatus("pending");
            update.setErrorCode(null);
            update.setErrorMsg(null);
            update.setFinishedAt(null);
            if (force) {
                update.setAttempts(0);
            }
            stepMapper.updateById(update);
            any = true;
        }
        if (!any) {
            throw new BusinessException(400, "没有可重试的步骤");
        }
        WorkflowRun runUpdate = new WorkflowRun();
        runUpdate.setId(runId);
        runUpdate.setStatus("queued");
        runUpdate.setErrorCode(null);
        runUpdate.setErrorMsg(null);
        runMapper.updateById(runUpdate);
        submitAfterCommit(runId);
    }

    private void resetStepForRetry(Long runId, WorkflowStepRun step) {
        WorkflowStepRun update = new WorkflowStepRun();
        update.setId(step.getId());
        update.setStatus("pending");
        update.setErrorCode(null);
        update.setErrorMsg(null);
        update.setFinishedAt(null);
        stepMapper.updateById(update);
        WorkflowRun runUpdate = new WorkflowRun();
        runUpdate.setId(runId);
        runUpdate.setStatus("queued");
        runUpdate.setErrorCode(null);
        runUpdate.setErrorMsg(null);
        runMapper.updateById(runUpdate);
        submitAfterCommit(runId);
    }

    private void validateInput(WorkflowDefinition definition, Map<String, Object> input) {
        for (WorkflowDefinition.FieldDef field : definition.getInputSchema()) {
            if (!field.isRequired()) {
                continue;
            }
            Object value = input == null ? null : input.get(field.getKey());
            if (value == null || String.valueOf(value).isBlank()
                    || (value instanceof List<?> list && list.isEmpty())) {
                throw new BusinessException(400, field.getLabel() + "不能为空");
            }
        }
    }

    private void validateRequiredFeatures(WorkflowDefinition definition) {
        for (WorkflowDefinition.StepDef step : definition.getSteps()) {
            if (step.isOptional() || !StringUtils.hasText(step.getFeatureCode())) {
                continue;
            }
            if (!featurePointsService.isFeatureEnabled(step.getFeatureCode())) {
                throw new BusinessException(403, step.getName() + " 暂未开放，无法运行该工作流");
            }
        }
    }

    private String title(WorkflowDefinition definition, Map<String, Object> input) {
        Object topic = input.get("topic");
        Object product = input.get("productName");
        String value = product != null && !String.valueOf(product).isBlank()
                ? String.valueOf(product) : (topic == null ? "" : String.valueOf(topic));
        return value.isBlank() ? definition.getName() : value;
    }

    private WorkflowDtos.CreateRunVO createRunVO(WorkflowRun run) {
        WorkflowDtos.CreateRunVO vo = new WorkflowDtos.CreateRunVO();
        vo.setRunId(run.getId());
        vo.setRunNo(run.getRunNo());
        vo.setStatus(run.getStatus());
        vo.setEstimatedPoints(run.getEstimatedPoints() == null ? 0 : run.getEstimatedPoints());
        vo.setStreamUrl("/api/workflows/agent/runs/" + run.getId() + "/stream");
        return vo;
    }

    private WorkflowDtos.RunVO toRunVO(WorkflowRun run, boolean withDetails) {
        WorkflowDtos.RunVO vo = new WorkflowDtos.RunVO();
        vo.setId(run.getId());
        vo.setRunNo(run.getRunNo());
        vo.setWorkflowCode(run.getWorkflowCode());
        vo.setTitle(run.getTitle());
        vo.setStatus(run.getStatus());
        vo.setCurrentStepKey(run.getCurrentStepKey());
        vo.setEstimatedPoints(run.getEstimatedPoints() == null ? 0 : run.getEstimatedPoints());
        vo.setActualPoints(run.getActualPoints() == null ? 0 : run.getActualPoints());
        Long artifactCount = artifactMapper.selectCount(new LambdaQueryWrapper<WorkflowArtifact>()
                .eq(WorkflowArtifact::getRunId, run.getId())
                .ne(WorkflowArtifact::getStatus, "superseded"));
        vo.setArtifactCount(artifactCount == null ? 0 : artifactCount);
        if (run.getStartedAt() != null) {
            java.time.LocalDateTime end = run.getFinishedAt() == null
                    ? LocalDateTime.now() : run.getFinishedAt();
            vo.setDurationMs(Math.max(0, java.time.Duration.between(run.getStartedAt(), end).toMillis()));
        }
        vo.setPublishFlowId(run.getPublishFlowId());
        vo.setCoverArtifactId(run.getCoverArtifactId());
        vo.setParentTaskId(run.getParentTaskId());
        vo.setErrorCode(run.getErrorCode());
        vo.setErrorMsg(run.getErrorMsg());
        vo.setCreatedAt(run.getCreatedAt());
        vo.setStartedAt(run.getStartedAt());
        vo.setFinishedAt(run.getFinishedAt());
        if (withDetails) {
            List<WorkflowStepRun> steps = stepMapper.selectList(new LambdaQueryWrapper<WorkflowStepRun>()
                    .eq(WorkflowStepRun::getRunId, run.getId())
                    .orderByAsc(WorkflowStepRun::getSeq));
            for (WorkflowStepRun step : steps) {
                WorkflowDtos.StepVO stepVO = new WorkflowDtos.StepVO();
                stepVO.setId(step.getId());
                stepVO.setStepKey(step.getStepKey());
                stepVO.setStepType(step.getStepType());
                stepVO.setName(step.getName());
                stepVO.setSeq(step.getSeq());
                stepVO.setStatus(step.getStatus());
                stepVO.setOptional(step.getOptional() != null && step.getOptional() == 1);
                stepVO.setPointsCost(step.getPointsCost());
                stepVO.setErrorMsg(step.getErrorMsg());
                stepVO.setStartedAt(step.getStartedAt());
                stepVO.setFinishedAt(step.getFinishedAt());
                vo.getSteps().add(stepVO);
            }
            for (WorkflowArtifact artifact : artifactService.list(run.getId())) {
                vo.getArtifacts().add(artifactService.toVO(artifact));
            }
        }
        return vo;
    }

    private WorkflowRun requireOwned(Long runId, Long userId) {
        WorkflowRun run = runId == null ? null : runMapper.selectById(runId);
        if (run == null) {
            throw new BusinessException(404, "工作流运行不存在");
        }
        if (!run.getUserId().equals(userId)) {
            throw new BusinessException(403, "无权限访问该运行");
        }
        return run;
    }

    private WorkflowStepRun findStep(Long runId, String stepKey) {
        if (!StringUtils.hasText(stepKey)) {
            return null;
        }
        return stepMapper.selectOne(new LambdaQueryWrapper<WorkflowStepRun>()
                .eq(WorkflowStepRun::getRunId, runId)
                .eq(WorkflowStepRun::getStepKey, stepKey)
                .last("LIMIT 1"));
    }

    private String platform(String code) {
        return switch (code) {
            case "xhs_note_pack" -> "小红书";
            case "douyin_product_video" -> "抖音";
            case "wechat_article_pack" -> "微信公众号";
            default -> "一站式工作流";
        };
    }

    private String defaultPlatform(String code) {
        return switch (code) {
            case "xhs_note_pack" -> "xiaohongshu";
            case "douyin_product_video" -> "douyin";
            case "wechat_article_pack" -> "wechat";
            default -> "xiaohongshu";
        };
    }

    /**
     * 目录展示的所需权限：优先使用模板声明，否则取必选步骤功能码对应的权限码。
     */
    private List<String> requiredPermissionsOf(WorkflowDefinition definition) {
        if (definition.getRequiredPermissions() != null && !definition.getRequiredPermissions().isEmpty()) {
            return definition.getRequiredPermissions();
        }
        Set<String> codes = new LinkedHashSet<>();
        for (WorkflowDefinition.StepDef step : definition.getSteps()) {
            if (!step.isOptional() && StringUtils.hasText(step.getFeatureCode())) {
                codes.add(membershipBenefitService.toPermissionCode(step.getFeatureCode()));
            }
        }
        return new ArrayList<>(codes);
    }

    private List<String> platformsOf(WorkflowDefinition definition) {
        return switch (definition.getCode()) {
            case "xhs_note_pack" -> List.of("小红书");
            case "douyin_product_video" -> List.of("抖音");
            case "wechat_article_pack" -> List.of("公众号");
            default -> List.of("通用");
        };
    }

    private String badgeOf(WorkflowDefinition definition) {
        return switch (definition.getCode()) {
            case "xhs_note_pack" -> "推荐";
            case "douyin_product_video" -> "耗时较长";
            case "ecommerce_launch_pack" -> "新品";
            case "brand_weekly_pack" -> "会员专享";
            default -> null;
        };
    }

    private String firstText(List<WorkflowArtifact> artifacts, String fallback) {
        for (WorkflowArtifact artifact : artifacts) {
            if (!"text".equals(artifact.getArtifactType()) || !StringUtils.hasText(artifact.getContent())) {
                continue;
            }
            String title = artifact.getTitle() == null ? "" : artifact.getTitle();
            if (title.contains("标题") || title.contains("文案")) {
                String content = artifact.getContent().replaceAll("\\s+", " ").trim();
                return content.length() > 40 ? content.substring(0, 40) : content;
            }
        }
        for (WorkflowArtifact artifact : artifacts) {
            if ("text".equals(artifact.getArtifactType()) && StringUtils.hasText(artifact.getContent())) {
                String content = artifact.getContent().replaceAll("\\s+", " ").trim();
                return content.length() > 40 ? content.substring(0, 40) : content;
            }
        }
        return fallback;
    }

    private String joinText(List<WorkflowArtifact> artifacts) {
        for (WorkflowArtifact artifact : artifacts) {
            if ("text".equals(artifact.getArtifactType())
                    && artifact.getTitle() != null
                    && artifact.getTitle().contains("正文")
                    && StringUtils.hasText(artifact.getContent())) {
                return artifact.getContent();
            }
        }
        StringBuilder sb = new StringBuilder();
        for (WorkflowArtifact artifact : artifacts) {
            if (!"text".equals(artifact.getArtifactType()) || !StringUtils.hasText(artifact.getContent())) {
                continue;
            }
            String title = artifact.getTitle() == null ? "" : artifact.getTitle();
            if (title.contains("质检") || title.contains("选题") || title.contains("卖点")) {
                continue;
            }
            if (sb.length() > 0) {
                sb.append("\n\n---\n\n");
            }
            sb.append(artifact.getContent());
        }
        return sb.length() == 0 ? "由一站式工作流生成，请补充发布正文。" : sb.toString();
    }

    private String stringArg(Map<String, Object> args, String key) {
        if (args == null || args.get(key) == null) {
            return null;
        }
        return String.valueOf(args.get(key));
    }

    private LocalDateTime parseDateTime(Object value) {
        if (value == null || String.valueOf(value).isBlank()) {
            return null;
        }
        String text = String.valueOf(value).trim().replace("T", " ");
        try {
            if (text.length() <= 16) {
                return LocalDateTime.parse(text, DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm"));
            }
            return LocalDateTime.parse(text.substring(0, 19),
                    DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss"));
        } catch (Exception e) {
            throw new BusinessException(400, "定时发布时间格式不正确");
        }
    }

    private String defaultOutputKey(WorkflowStepRun step) {
        return switch (step.getStepType()) {
            case "VIDEO_SCRIPT" -> "script";
            case "TEXT_GENERATE" -> "text";
            default -> "text";
        };
    }

    private boolean boolValue(Object value) {
        return WorkflowTemplateRenderer.boolValue(value, false);
    }
}
