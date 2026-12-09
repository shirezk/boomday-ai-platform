package com.marketing.generator.service.impl;

import cn.hutool.json.JSONUtil;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.marketing.generator.common.BusinessException;
import com.marketing.generator.dto.AuditRecordVO;
import com.marketing.generator.dto.aitoearn.PublishFlowDTO;
import com.marketing.generator.dto.aitoearn.PublishResultVO;
import com.marketing.generator.dto.publish.CreatePublishDTO;
import com.marketing.generator.dto.publish.PublishFlowVO;
import com.marketing.generator.engine.PlatformConfig;
import com.marketing.generator.engine.PlatformConfigItem;
import com.marketing.generator.entity.AitoEarnPlatformAccount;
import com.marketing.generator.entity.GenTask;
import com.marketing.generator.entity.PublishFlow;
import com.marketing.generator.entity.PublishRecord;
import com.marketing.generator.integration.aitoearn.AitoEarnPublishService;
import com.marketing.generator.mapper.AitoEarnPlatformAccountMapper;
import com.marketing.generator.mapper.GenTaskMapper;
import com.marketing.generator.mapper.PublishFlowMapper;
import com.marketing.generator.mapper.PublishRecordMapper;
import com.marketing.generator.service.AuditService;
import com.marketing.generator.service.GenTaskService;
import com.marketing.generator.service.NotificationService;
import com.marketing.generator.service.PublishService;
import com.marketing.generator.service.TaskRefundService;
import com.marketing.generator.service.WorkspaceService;
import io.micrometer.core.instrument.MeterRegistry;
import lombok.extern.slf4j.Slf4j;
import org.slf4j.MDC;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.util.StringUtils;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

/**
 * 多平台发布服务实现。
 * <ul>
 *   <li>createPublish：审核门禁 -> 保存发布流 + 每平台 publish_record（短事务，外部调用在事务外）</li>
 *   <li>executePublish：原子领取后执行，避免与调度器/多实例重复发布</li>
 *   <li>executeDuePublishes：调度器入口，领取到期任务并恢复过期租约</li>
 *   <li>getStatus：返回发布流 + 各平台记录</li>
 * </ul>
 */
@Slf4j
@Service
public class PublishServiceImpl implements PublishService {

    private static final int MAX_ATTEMPTS = 3;
    private static final int SCHEDULER_BATCH = 20;
    private static final int AUDIT_MEDIA_LIMIT = 3;
    private static final String INSTANCE_ID = "pub-" + UUID.randomUUID().toString().substring(0, 8);

    private final PublishFlowMapper publishFlowMapper;
    private final PublishRecordMapper publishRecordMapper;
    private final AitoEarnPlatformAccountMapper platformAccountMapper;
    private final AitoEarnPublishService aitoEarnPublishService;
    private final PlatformConfig platformConfig;
    private final AuditService auditService;
    private final GenTaskMapper genTaskMapper;
    private final GenTaskService genTaskService;
    private final TransactionTemplate transactionTemplate;
    private final MeterRegistry meterRegistry;
    private final WorkspaceService workspaceService;
    private final TaskRefundService taskRefundService;
    private final NotificationService notificationService;

    @Value("${app.publish.max-execution-minutes:30}")
    private long maxExecutionMinutes;

    public PublishServiceImpl(PublishFlowMapper publishFlowMapper,
                              PublishRecordMapper publishRecordMapper,
                              AitoEarnPlatformAccountMapper platformAccountMapper,
                              AitoEarnPublishService aitoEarnPublishService,
                              PlatformConfig platformConfig,
                              AuditService auditService,
                              GenTaskMapper genTaskMapper,
                              GenTaskService genTaskService,
                              PlatformTransactionManager transactionManager,
                              MeterRegistry meterRegistry,
                              WorkspaceService workspaceService,
                              TaskRefundService taskRefundService,
                              NotificationService notificationService) {
        this.publishFlowMapper = publishFlowMapper;
        this.publishRecordMapper = publishRecordMapper;
        this.platformAccountMapper = platformAccountMapper;
        this.aitoEarnPublishService = aitoEarnPublishService;
        this.platformConfig = platformConfig;
        this.auditService = auditService;
        this.genTaskMapper = genTaskMapper;
        this.genTaskService = genTaskService;
        this.transactionTemplate = new TransactionTemplate(transactionManager);
        this.meterRegistry = meterRegistry;
        this.workspaceService = workspaceService;
        this.taskRefundService = taskRefundService;
        this.notificationService = notificationService;
    }

    @Override
    public Long createPublish(CreatePublishDTO dto, Long userId) {
        return createPublish(dto, userId, null);
    }

    @Override
    public Long createPublish(CreatePublishDTO dto, Long userId, Long genTaskId) {
        requireLogin(userId);
        if (dto == null) {
            throw new BusinessException(400, "发布请求不能为空");
        }
        List<String> platforms = normalizePlatforms(dto.getPlatforms());
        if (platforms.isEmpty()) {
            throw new BusinessException(400, "至少选择一个目标平台");
        }
        Map<String, Long> accountIdByPlatform = resolveAccountSelection(dto.getPlatformAccounts(), platforms, userId);

        // 审核门禁在事务外执行，避免外部审核调用拉长数据库事务
        AuditGate gate = runAuditGate(dto, userId);

        PublishFlow flow = new PublishFlow();
        flow.setUserId(userId);
        flow.setWorkspaceId(workspaceService.defaultWorkspaceId(userId));
        flow.setTitle(trimTo(dto.getTitle(), 255));
        flow.setBody(dto.getBody());
        flow.setMediaUrls(JSONUtil.toJsonStr(dto.getMediaUrls() == null ? Collections.emptyList() : dto.getMediaUrls()));
        flow.setPlatforms(JSONUtil.toJsonStr(platforms));
        flow.setScheduledAt(dto.getScheduledAt());
        flow.setStatus(PublishStatusResolver.PENDING);
        flow.setAuditStatus(gate.status());
        flow.setAuditRecordId(gate.recordId());
        flow.setGenTaskId(genTaskId);
        flow.setTemplateId(dto.getTemplateId());
        flow.setBrandId(dto.getBrandId());
        flow.setAttemptCount(0);
        applyGenTaskAssociation(flow, genTaskId);

        transactionTemplate.executeWithoutResult(status -> {
            publishFlowMapper.insert(flow);
            for (String platform : platforms) {
                PublishRecord record = new PublishRecord();
                record.setFlowId(flow.getId());
                record.setPlatform(platform);
                record.setAccountId(accountIdByPlatform.get(platform));
                record.setStatus(PublishStatusResolver.PENDING);
                publishRecordMapper.insert(record);
            }
        });
        return flow.getId();
    }

    @Override
    public void executePublish(Long flowId, Long userId) {
        requireLogin(userId);
        if (flowId == null) {
            throw new BusinessException(400, "flowId 不能为空");
        }
        PublishFlow flow = publishFlowMapper.selectById(flowId);
        if (flow == null) {
            throw new BusinessException(404, "发布流不存在");
        }
        if (!flow.getUserId().equals(userId)) {
            throw new BusinessException(403, "无权操作该发布流");
        }
        if (PublishStatusResolver.COMPLETED.equalsIgnoreCase(flow.getStatus())
                || PublishStatusResolver.PARTIAL_SUCCESS.equalsIgnoreCase(flow.getStatus())) {
            throw new BusinessException(409, "发布流已完成，不可重复执行");
        }
        if (PublishStatusResolver.CANCELLED.equalsIgnoreCase(flow.getStatus())) {
            throw new BusinessException(409, "发布流已取消，不可执行");
        }
        if (PublishStatusResolver.PAUSED.equalsIgnoreCase(flow.getStatus())) {
            throw new BusinessException(409, "发布流已暂停，请先恢复后再执行");
        }
        if (!"passed".equalsIgnoreCase(flow.getAuditStatus())) {
            throw new BusinessException(409, "内容尚未通过审核，暂不能发布");
        }
        int claimed = publishFlowMapper.claimForExecution(flowId, INSTANCE_ID, 1);
        if (claimed == 0) {
            throw new BusinessException(409, "发布流正在执行或已完成，请勿重复触发");
        }
        PublishFlow claimedFlow = publishFlowMapper.selectById(flowId);
        if (claimedFlow != null) {
            runExecution(claimedFlow);
        }
    }

    @Override
    public int executeDuePublishes() {
        int processed = 0;
        List<Long> dueIds = publishFlowMapper.selectDueIds(SCHEDULER_BATCH);
        if (dueIds != null) {
            for (Long id : dueIds) {
                if (publishFlowMapper.claimForExecution(id, INSTANCE_ID, 0) == 1) {
                    PublishFlow flow = publishFlowMapper.selectById(id);
                    if (flow != null) {
                        log.info("发布调度器领取发布流 flowId={}", id);
                        runExecution(flow);
                        processed++;
                    }
                }
            }
        }
        processed += recoverExpiredLeases();
        return processed;
    }

    @Override
    public PublishFlowVO getStatus(Long flowId, Long userId) {
        requireLogin(userId);
        if (flowId == null) {
            throw new BusinessException(400, "flowId 不能为空");
        }
        PublishFlow flow = publishFlowMapper.selectById(flowId);
        if (flow == null) {
            throw new BusinessException(404, "发布流不存在");
        }
        if (!flow.getUserId().equals(userId)) {
            throw new BusinessException(403, "无权查看该发布流");
        }
        return toFlowVO(flow, loadRecords(flowId));
    }

    @Override
    public Page<PublishFlowVO> listPublishes(Long userId, int page, int size) {
        requireLogin(userId);
        int pageNo = page <= 0 ? 1 : page;
        int pageSize = size <= 0 ? 10 : Math.min(size, 50);
        Page<PublishFlow> modelPage = new Page<>(pageNo, pageSize);
        LambdaQueryWrapper<PublishFlow> wrapper = new LambdaQueryWrapper<PublishFlow>()
                .eq(PublishFlow::getUserId, userId)
                .orderByDesc(PublishFlow::getCreatedAt)
                .orderByDesc(PublishFlow::getId);
        publishFlowMapper.selectPage(modelPage, wrapper);

        Page<PublishFlowVO> voPage = new Page<>(modelPage.getCurrent(), modelPage.getSize(), modelPage.getTotal());
        List<PublishFlowVO> records = new ArrayList<>();
        if (modelPage.getRecords() != null) {
            for (PublishFlow flow : modelPage.getRecords()) {
                records.add(toFlowVO(flow, loadRecords(flow.getId())));
            }
        }
        voPage.setRecords(records);
        return voPage;
    }

    @Override
    public Page<PublishFlowVO> pageAuditQueue(String auditStatus, int page, int size) {
        int pageNo = page <= 0 ? 1 : page;
        int pageSize = size <= 0 ? 10 : Math.min(size, 50);
        String status = StringUtils.hasText(auditStatus) ? auditStatus : "pending";
        Page<PublishFlow> modelPage = new Page<>(pageNo, pageSize);
        LambdaQueryWrapper<PublishFlow> wrapper = new LambdaQueryWrapper<PublishFlow>()
                .eq(PublishFlow::getAuditStatus, status)
                .orderByDesc(PublishFlow::getId);
        publishFlowMapper.selectPage(modelPage, wrapper);

        Page<PublishFlowVO> voPage = new Page<>(modelPage.getCurrent(), modelPage.getSize(), modelPage.getTotal());
        List<PublishFlowVO> records = new ArrayList<>();
        if (modelPage.getRecords() != null) {
            for (PublishFlow flow : modelPage.getRecords()) {
                records.add(toFlowVO(flow, loadRecords(flow.getId())));
            }
        }
        voPage.setRecords(records);
        return voPage;
    }

    @Override
    public void reviewAudit(Long flowId, String result, String remark, Long reviewerId) {
        if (flowId == null) {
            throw new BusinessException(400, "flowId 不能为空");
        }
        String target;
        if ("passed".equalsIgnoreCase(result)) {
            target = "passed";
        } else if ("rejected".equalsIgnoreCase(result)) {
            target = "rejected";
        } else {
            throw new BusinessException(400, "无效的复核结果，允许: passed/rejected");
        }
        PublishFlow flow = publishFlowMapper.selectById(flowId);
        if (flow == null) {
            throw new BusinessException(404, "发布流不存在");
        }
        LambdaUpdateWrapper<PublishFlow> update = new LambdaUpdateWrapper<PublishFlow>()
                .eq(PublishFlow::getId, flowId)
                .set(PublishFlow::getAuditStatus, target);
        publishFlowMapper.update(null, update);

        if (flow.getAuditRecordId() != null) {
            try {
                auditService.review(flow.getAuditRecordId(),
                        "passed".equals(target) ? "review_passed" : "review_violated",
                        remark, reviewerId);
            } catch (Exception e) {
                log.warn("同步审核记录失败 flowId={} auditRecordId={}: {}",
                        flowId, flow.getAuditRecordId(), e.getMessage());
            }
        }

        // 审核结果及时通知发布者，拒绝时附带原因便于修改后重新提交
        if (flow.getUserId() != null) {
            try {
                String title = "passed".equals(target) ? "发布审核通过" : "发布审核未通过";
                String content = "passed".equals(target)
                        ? "您提交的发布内容《" + flow.getTitle() + "》已通过审核，将按计划发布。"
                        : "您提交的发布内容《" + flow.getTitle() + "》未通过审核"
                            + (StringUtils.hasText(remark) ? "，原因：" + remark : "，请修改后重新提交。");
                notificationService.notifyWithBiz(flow.getUserId(), "publish", title, content,
                        "publish", flowId, true);
            } catch (Exception e) {
                log.warn("发布审核通知失败 flowId={}: {}", flowId, e.getMessage());
            }
        }
    }

    @Override
    public void cancelPublish(Long flowId, Long userId) {
        requireLogin(userId);
        PublishFlow flow = requireOwnedFlow(flowId, userId);
        if (PublishStatusResolver.PUBLISHING.equalsIgnoreCase(flow.getStatus())) {
            throw new BusinessException(409, "发布流正在执行中，无法取消");
        }
        if (PublishStatusResolver.isTerminal(flow.getStatus())) {
            throw new BusinessException(409, "发布流已结束，无法取消");
        }
        int updated = publishFlowMapper.cancelIfPending(flowId, userId);
        if (updated == 0) {
            throw new BusinessException(409, "当前状态不允许取消");
        }
        refundFlow(flow, "发布已取消");
    }

    @Override
    public boolean cancelByTaskId(Long taskId, Long userId) {
        requireLogin(userId);
        if (taskId == null) {
            return false;
        }
        PublishFlow flow = publishFlowMapper.selectOne(new LambdaQueryWrapper<PublishFlow>()
                .eq(PublishFlow::getGenTaskId, taskId)
                .eq(PublishFlow::getUserId, userId)
                .orderByDesc(PublishFlow::getId)
                .last("LIMIT 1"));
        if (flow == null) {
            return false;
        }
        int updated = publishFlowMapper.cancelForce(flow.getId(), userId, "用户取消发布任务");
        if (updated > 0) {
            refundFlow(flow, "用户取消发布任务");
            syncGenTaskStatus(flow, "CANCELLED", "用户取消发布任务");
            log.info("发布流已按任务取消, flowId={}, taskId={}", flow.getId(), taskId);
        }
        return updated > 0;
    }

    @Override
    public void pausePublish(Long flowId, Long userId) {
        requireLogin(userId);
        requireOwnedFlow(flowId, userId);
        int updated = publishFlowMapper.pauseIfPending(flowId, userId);
        if (updated == 0) {
            throw new BusinessException(409, "仅待发布状态可暂停");
        }
    }

    @Override
    public void resumePublish(Long flowId, Long userId) {
        requireLogin(userId);
        requireOwnedFlow(flowId, userId);
        int updated = publishFlowMapper.resumeIfPaused(flowId, userId);
        if (updated == 0) {
            throw new BusinessException(409, "仅暂停状态可恢复");
        }
    }

    @Override
    public Long copyPublish(Long flowId, Long userId) {
        requireLogin(userId);
        PublishFlow source = requireOwnedFlow(flowId, userId);
        CreatePublishDTO dto = new CreatePublishDTO();
        dto.setTitle(source.getTitle());
        dto.setBody(source.getBody());
        dto.setMediaUrls(parseStringList(source.getMediaUrls()));
        List<String> platforms = parseStringList(source.getPlatforms());
        dto.setPlatforms(platforms);
        dto.setScheduledAt(source.getScheduledAt());
        dto.setTemplateId(source.getTemplateId());
        dto.setBrandId(source.getBrandId());
        dto.setPlatformAccounts(buildAccountSelectionFromRecords(flowId, platforms));
        return createPublish(dto, userId, source.getGenTaskId());
    }

    private PublishFlow requireOwnedFlow(Long flowId, Long userId) {
        if (flowId == null) {
            throw new BusinessException(400, "flowId 不能为空");
        }
        PublishFlow flow = publishFlowMapper.selectById(flowId);
        if (flow == null) {
            throw new BusinessException(404, "发布流不存在");
        }
        if (!flow.getUserId().equals(userId)) {
            throw new BusinessException(403, "无权操作该发布流");
        }
        return flow;
    }

    private Map<String, Long> buildAccountSelectionFromRecords(Long flowId, List<String> platforms) {
        Map<String, Long> selection = new LinkedHashMap<>();
        for (PublishRecord r : loadRecords(flowId)) {
            if (r.getAccountId() != null && platforms.contains(r.getPlatform())) {
                selection.put(r.getPlatform(), r.getAccountId());
            }
        }
        return selection;
    }

    // ====== 执行链路 ======

    private void runExecution(PublishFlow flow) {
        syncGenTaskStatus(flow, "RUNNING", null);
        MDC.put("flowId", String.valueOf(flow.getId()));
        long start = System.currentTimeMillis();
        try {
            doExecute(flow);
        } finally {
            MDC.remove("flowId");
            try {
                meterRegistry.timer("marketgen.publish.execution")
                        .record(System.currentTimeMillis() - start, TimeUnit.MILLISECONDS);
            } catch (Exception e) {
                log.debug("记录发布耗时指标失败: {}", e.getMessage());
            }
        }
    }

    private void doExecute(PublishFlow flow) {
        List<String> allPlatforms = parseStringList(flow.getPlatforms());
        List<String> targets = pendingPlatforms(flow.getId(), allPlatforms);
        if (targets.isEmpty()) {
            publishFlowMapper.finishExecution(flow.getId(), PublishStatusResolver.COMPLETED, null, null);
            return;
        }
        try {
            PublishFlowDTO dto = buildAdaptedDTO(flow, targets);
            dto.setPlatformAccounts(resolveRemoteAccountMap(flow.getId(), targets));
            Long remoteFlowId = aitoEarnPublishService.createFlow(dto, flow.getUserId());
            log.info("AiToEarn createFlow 返回 flowId={} (本地 flowId={})", remoteFlowId, flow.getId());
            publishFlowMapper.bindRemoteFlow(flow.getId(), remoteFlowId);

            List<PublishResultVO> results = aitoEarnPublishService.executeFlow(remoteFlowId, flow.getUserId());
            if (results != null && !results.isEmpty()) {
                applyResults(flow.getId(), results);
            }
            finalizeByRecords(flow);
        } catch (Exception e) {
            log.error("执行发布失败 flowId={}: {}", flow.getId(), e.getMessage(), e);
            markAllFailed(flow.getId(), targets, e.getMessage());
            scheduleRetry(flow, e.getMessage());
        }
    }

    /**
     * 恢复租约过期的 publishing 记录：已绑定远程流的走状态轮询，未绑定的视为执行中断。
     */
    private int recoverExpiredLeases() {
        List<PublishFlow> expired = publishFlowMapper.selectExpiredLeases(SCHEDULER_BATCH);
        if (expired == null || expired.isEmpty()) {
            return 0;
        }
        int processed = 0;
        for (PublishFlow flow : expired) {
            if (flow.getRemoteFlowId() != null) {
                pollRemoteFlow(flow);
            } else {
                scheduleRetry(flow, flow.getLastError() != null ? flow.getLastError() : "执行中断，重新排队");
            }
            processed++;
        }
        return processed;
    }

    private void pollRemoteFlow(PublishFlow flow) {
        try {
            if (isExecutionTimedOut(flow)) {
                failTimedOut(flow);
                return;
            }
            List<PublishResultVO> results = aitoEarnPublishService.getFlowStatus(flow.getRemoteFlowId(), flow.getUserId());
            if (results == null || results.isEmpty()) {
                publishFlowMapper.extendLease(flow.getId());
                return;
            }
            applyResults(flow.getId(), results);
            finalizeByRecords(flow);
        } catch (Exception e) {
            log.warn("轮询发布状态失败 flowId={}: {}", flow.getId(), e.getMessage());
            publishFlowMapper.extendLease(flow.getId());
        }
    }

    private void finalizeByRecords(PublishFlow flow) {
        List<PublishRecord> records = loadRecords(flow.getId());
        int success = 0;
        int failed = 0;
        int pending = 0;
        String firstError = null;
        for (PublishRecord record : records) {
            if ("success".equalsIgnoreCase(record.getStatus())) {
                success++;
            } else if ("failed".equalsIgnoreCase(record.getStatus())) {
                failed++;
                if (firstError == null) {
                    firstError = record.getError();
                }
            } else {
                pending++;
            }
        }
        String finalStatus = PublishStatusResolver.resolveFinalStatus(records.size(), success, failed, pending);
        if (PublishStatusResolver.PUBLISHING.equals(finalStatus)) {
            if (isExecutionTimedOut(flow)) {
                failTimedOut(flow);
                return;
            }
            // 平台仍在异步处理，延长租约等待下一轮轮询
            publishFlowMapper.extendLease(flow.getId());
            return;
        }
        if (PublishStatusResolver.FAILED.equals(finalStatus)) {
            scheduleRetry(flow, firstError);
            return;
        }
        publishFlowMapper.finishExecution(flow.getId(), finalStatus, null, null);
        if (PublishStatusResolver.PARTIAL_SUCCESS.equals(finalStatus)) {
            syncGenTaskStatus(flow, "SUCCESS",
                    firstError == null ? "部分平台发布失败" : "部分平台发布失败：" + firstError);
            notifyPublishFailure(flow, "部分平台发布失败",
                    "「" + flowTitle(flow) + "」有平台发布失败，请到发布中心查看并重试。"
                            + (firstError == null ? "" : "原因：" + firstError));
        } else {
            syncGenTaskStatus(flow, "SUCCESS", null);
        }
        meterRegistry.counter("marketgen.publish.flows", "status", finalStatus).increment();
    }

    private void scheduleRetry(PublishFlow flow, String error) {
        int attempts = flow.getAttemptCount() == null ? 1 : flow.getAttemptCount();
        String reason = trimTo(error, 65000);
        if (attempts < MAX_ATTEMPTS) {
            LocalDateTime nextRetryAt = PublishStatusResolver.nextRetryAt(attempts);
            log.warn("发布失败，{} 后重试 (flowId={}, attempts={})", nextRetryAt, flow.getId(), attempts);
            publishFlowMapper.finishExecution(flow.getId(), PublishStatusResolver.PENDING, nextRetryAt, reason);
            flow.setNextRetryAt(nextRetryAt);
            syncGenTaskStatus(flow, "PENDING", reason);
            meterRegistry.counter("marketgen.publish.flows", "status", "retry").increment();
        } else {
            publishFlowMapper.finishExecution(flow.getId(), PublishStatusResolver.FAILED, null, reason);
            syncGenTaskStatus(flow, "FAILED", reason);
            refundFlow(flow, "发布重试耗尽");
            notifyPublishFailure(flow, "发布失败",
                    "「" + flowTitle(flow) + "」多次重试后仍未成功，本次积分已退回。"
                            + (reason == null ? "" : "原因：" + trimTo(reason, 200)));
            meterRegistry.counter("marketgen.publish.flows", "status", PublishStatusResolver.FAILED).increment();
        }
    }

    /**
     * 发布失败/部分成功时写入站内通知，便于用户回到发布中心处理。
     */
    private void notifyPublishFailure(PublishFlow flow, String title, String content) {
        if (flow == null || flow.getUserId() == null) {
            return;
        }
        try {
            notificationService.notifyWithBiz(flow.getUserId(), "publish", title, content,
                    "publish", flow.getId(), true);
        } catch (Exception e) {
            log.warn("发布失败通知写入异常 flowId={}: {}", flow.getId(), e.getMessage());
        }
    }

    private String flowTitle(PublishFlow flow) {
        return StringUtils.hasText(flow.getTitle()) ? flow.getTitle() : "未命名发布";
    }

    /**
     * 发布流进入失败/取消终态时按发布任务退回积分，退款本身按任务幂等。
     */
    private void refundFlow(PublishFlow flow, String reason) {
        if (flow == null || flow.getGenTaskId() == null) {
            return;
        }
        try {
            taskRefundService.refundTask(flow.getGenTaskId(), flow.getUserId(), reason);
        } catch (Exception e) {
            log.warn("发布流退款异常 flowId={}: {}", flow.getId(), e.getMessage());
        }
    }

    /**
     * 发布流执行超过上限时收敛为失败，避免任务历史长期停留在执行中。
     */
    private boolean isExecutionTimedOut(PublishFlow flow) {
        if (flow == null || !PublishStatusResolver.PUBLISHING.equalsIgnoreCase(flow.getStatus())) {
            return false;
        }
        LocalDateTime start = flow.getUpdatedAt() != null ? flow.getUpdatedAt() : flow.getCreatedAt();
        long limit = Math.max(1, maxExecutionMinutes);
        return start != null && Duration.between(start, LocalDateTime.now()).toMinutes() >= limit;
    }

    private void failTimedOut(PublishFlow flow) {
        List<String> targets = pendingPlatforms(flow.getId(), parseStringList(flow.getPlatforms()));
        if (!targets.isEmpty()) {
            markAllFailed(flow.getId(), targets, "发布执行超时");
        }
        publishFlowMapper.finishExecution(flow.getId(), PublishStatusResolver.FAILED, null, "发布执行超时");
        syncGenTaskStatus(flow, "FAILED", "发布执行超时");
        refundFlow(flow, "发布执行超时");
        notifyPublishFailure(flow, "发布超时",
                "「" + flowTitle(flow) + "」发布执行超时，本次积分已退回，请到发布中心重试。");
        meterRegistry.counter("marketgen.publish.flows", "status", "failed_timeout").increment();
        log.warn("发布流执行超时，已置为失败 flowId={}", flow.getId());
    }

    /**
     * 把发布流终态同步到任务历史，保证“多平台发布”任务不会长期停在执行中。
     */
    private void syncGenTaskStatus(PublishFlow flow, String status, String error) {
        if (flow == null || flow.getGenTaskId() == null) {
            return;
        }
        GenTask task = genTaskMapper.selectById(flow.getGenTaskId());
        if (task == null || !"publish".equals(task.getModule())) {
            return;
        }
        try {
            if ("SUCCESS".equals(status)) {
                genTaskService.markSuccess(task.getId(), null);
                if (StringUtils.hasText(error)) {
                    GenTask update = new GenTask();
                    update.setId(task.getId());
                    update.setErrorMsg(error);
                    genTaskMapper.updateById(update);
                }
            } else if ("FAILED".equals(status)) {
                genTaskService.markFailed(task.getId(), error);
            } else if ("CANCELLED".equals(status)) {
                GenTask update = new GenTask();
                update.setId(task.getId());
                update.setStatus("CANCELLED");
                update.setFinishTime(LocalDateTime.now());
                update.setErrorMsg(error);
                genTaskMapper.updateById(update);
            } else if ("PENDING".equals(status)) {
                GenTask update = new GenTask();
                update.setId(task.getId());
                update.setStatus("PENDING");
                update.setNextRetryAt(flow.getNextRetryAt());
                update.setErrorMsg(error);
                genTaskMapper.updateById(update);
            } else if ("RUNNING".equals(status)) {
                if ("CANCELLED".equals(task.getStatus()) || "SUCCESS".equals(task.getStatus())) {
                    return;
                }
                GenTask update = new GenTask();
                update.setId(task.getId());
                update.setStatus("RUNNING");
                update.setNextRetryAt(null);
                genTaskMapper.updateById(update);
            }
        } catch (Exception e) {
            log.warn("同步发布任务状态失败 flowId={}, taskId={}: {}", flow.getId(), task.getId(), e.getMessage());
        }
    }

    // ====== 审核 ======

    private AuditGate runAuditGate(CreatePublishDTO dto, Long userId) {
        Long recordId = null;
        boolean pending = false;
        try {
            String text = joinText(dto.getTitle(), dto.getBody());
            if (StringUtils.hasText(text)) {
                AuditRecordVO result = auditService.auditText(text, userId);
                if ("auto_violation".equals(result.getStatus())) {
                    meterRegistry.counter("marketgen.publish.audit.blocked", "type", "text").increment();
                    throw new BusinessException(400, "内容未通过审核，禁止发布: " + riskWords(result));
                }
                recordId = result.getId();
                pending = !"auto_passed".equals(result.getStatus());
            }
            int audited = 0;
            if (dto.getMediaUrls() != null) {
                for (String mediaUrl : dto.getMediaUrls()) {
                    if (!StringUtils.hasText(mediaUrl)) {
                        continue;
                    }
                    if (++audited > AUDIT_MEDIA_LIMIT) {
                        break;
                    }
                    AuditRecordVO result = auditService.auditImage(mediaUrl, userId);
                    if ("auto_violation".equals(result.getStatus())) {
                        meterRegistry.counter("marketgen.publish.audit.blocked", "type", "image").increment();
                        throw new BusinessException(400, "媒体内容未通过审核，禁止发布: " + mediaUrl);
                    }
                    if (recordId == null) {
                        recordId = result.getId();
                    }
                    if (!"auto_passed".equals(result.getStatus())) {
                        pending = true;
                    }
                }
            }
        } catch (BusinessException e) {
            throw e;
        } catch (Exception e) {
            // 审核服务不可用时转入人工复核，避免误放行
            log.warn("发布审核调用失败，转为待人工复核: {}", e.getMessage());
            return new AuditGate("pending", recordId);
        }
        return new AuditGate(pending ? "pending" : "passed", recordId);
    }

    private String riskWords(AuditRecordVO result) {
        return StringUtils.hasText(result.getRiskWords()) ? result.getRiskWords() : "风险等级 " + result.getRiskLevel();
    }

    private String joinText(String title, String body) {
        StringBuilder sb = new StringBuilder();
        if (StringUtils.hasText(title)) {
            sb.append(title);
        }
        if (StringUtils.hasText(body)) {
            if (sb.length() > 0) {
                sb.append('\n');
            }
            sb.append(body);
        }
        return sb.toString();
    }

    private void applyGenTaskAssociation(PublishFlow flow, Long genTaskId) {
        if (genTaskId == null) {
            return;
        }
        GenTask task = genTaskMapper.selectById(genTaskId);
        if (task == null) {
            return;
        }
        if (task.getUserId() != null && !task.getUserId().equals(flow.getUserId())) {
            throw new BusinessException(403, "无权关联该生成任务");
        }
        if (flow.getTemplateId() == null) {
            flow.setTemplateId(task.getTemplateId());
        }
        if (flow.getBrandId() == null) {
            flow.setBrandId(task.getBrandId());
        }
    }

    private record AuditGate(String status, Long recordId) {
    }

    // ====== 内部工具方法 ======

    private Long requireLogin(Long userId) {
        if (userId == null) {
            throw new BusinessException(401, "未登录");
        }
        return userId;
    }

    private List<String> normalizePlatforms(List<String> platforms) {
        if (platforms == null || platforms.isEmpty()) {
            return Collections.emptyList();
        }
        Set<String> set = new LinkedHashSet<>();
        for (String p : platforms) {
            if (StringUtils.hasText(p)) {
                set.add(p.trim());
            }
        }
        return new ArrayList<>(set);
    }

    private List<String> parseStringList(String json) {
        if (!StringUtils.hasText(json)) {
            return Collections.emptyList();
        }
        try {
            return JSONUtil.toList(json, String.class);
        } catch (Exception e) {
            log.warn("解析 platforms JSON 失败: {}: {}", json, e.getMessage());
            return Collections.emptyList();
        }
    }

    /**
     * 只重试尚未成功的平台，避免重复发布已成功内容。
     */
    private List<String> pendingPlatforms(Long flowId, List<String> allPlatforms) {
        Map<String, String> statusByPlatform = new LinkedHashMap<>();
        for (PublishRecord record : loadRecords(flowId)) {
            statusByPlatform.put(record.getPlatform(), record.getStatus());
        }
        List<String> targets = new ArrayList<>();
        for (String platform : allPlatforms) {
            if (!"success".equalsIgnoreCase(statusByPlatform.get(platform))) {
                targets.add(platform);
            }
        }
        return targets;
    }

    /**
     * 校验用户传入的平台账号选择，返回 platform -> accountId（仅包含有选择的平台）。
     * 校验规则：账号必须存在、属于当前用户、且平台与目标平台匹配。
     */
    private Map<String, Long> resolveAccountSelection(Map<String, Long> selected, List<String> platforms, Long userId) {
        Map<String, Long> result = new LinkedHashMap<>();
        if (selected == null || selected.isEmpty()) {
            return result;
        }
        for (String platform : platforms) {
            Long accountId = selected.get(platform);
            if (accountId == null) {
                continue;
            }
            AitoEarnPlatformAccount account = platformAccountMapper.selectById(accountId);
            if (account == null) {
                throw new BusinessException(400, "平台账号不存在: " + platform);
            }
            if (!userId.equals(account.getUserId())) {
                throw new BusinessException(403, "无权使用该平台账号: " + platform);
            }
            if (!platform.equalsIgnoreCase(account.getPlatform())) {
                throw new BusinessException(400, "账号与目标平台不匹配: " + platform);
            }
            result.put(platform, accountId);
        }
        return result;
    }

    /**
     * 根据发布记录上的 accountId 解析出 platform -> aitoearnAccountId，供远端发布使用。
     */
    private Map<String, String> resolveRemoteAccountMap(Long flowId, List<String> targets) {
        Map<String, String> map = new LinkedHashMap<>();
        List<PublishRecord> records = loadRecords(flowId);
        Set<Long> accountIds = new LinkedHashSet<>();
        for (PublishRecord r : records) {
            if (r.getAccountId() != null && targets.contains(r.getPlatform())) {
                accountIds.add(r.getAccountId());
            }
        }
        if (accountIds.isEmpty()) {
            return map;
        }
        List<AitoEarnPlatformAccount> accounts = platformAccountMapper.selectBatchIds(accountIds);
        Map<Long, AitoEarnPlatformAccount> byId = new LinkedHashMap<>();
        if (accounts != null) {
            for (AitoEarnPlatformAccount a : accounts) {
                byId.put(a.getId(), a);
            }
        }
        for (PublishRecord r : records) {
            if (r.getAccountId() == null || !targets.contains(r.getPlatform())) {
                continue;
            }
            AitoEarnPlatformAccount a = byId.get(r.getAccountId());
            if (a != null && StringUtils.hasText(a.getAitoearnAccountId())) {
                map.put(r.getPlatform(), a.getAitoearnAccountId());
            }
        }
        return map;
    }

    /**
     * 平台内容适配：用 PlatformConfig 校验各平台标题/正文字数限制。
     */
    private PublishFlowDTO buildAdaptedDTO(PublishFlow flow, List<String> platforms) {
        String originalTitle = flow.getTitle();
        String originalBody = flow.getBody();

        int minTitleLimit = Integer.MAX_VALUE;
        int minBodyLimit = Integer.MAX_VALUE;
        boolean hasBodyLimit = false;
        for (String p : platforms) {
            PlatformConfigItem cfg = platformConfig.getConfig(p);
            if (cfg == null) {
                log.warn("内容适配：未找到平台 {} 的配置，跳过该校验", p);
                continue;
            }
            if (cfg.getMaxTitleLength() > 0 && cfg.getMaxTitleLength() < minTitleLimit) {
                minTitleLimit = cfg.getMaxTitleLength();
            }
            if (cfg.getMaxBodyLength() > 0 && cfg.getMaxBodyLength() < minBodyLimit) {
                minBodyLimit = cfg.getMaxBodyLength();
                hasBodyLimit = true;
            }
        }

        String adaptedTitle = originalTitle;
        if (adaptedTitle != null && minTitleLimit != Integer.MAX_VALUE && adaptedTitle.length() > minTitleLimit) {
            log.warn("内容适配：标题超长({} > {})，已截断 (flowId={})",
                    adaptedTitle.length(), minTitleLimit, flow.getId());
            adaptedTitle = adaptedTitle.substring(0, Math.max(0, minTitleLimit));
        }
        String adaptedBody = originalBody;
        if (adaptedBody != null && hasBodyLimit && adaptedBody.length() > minBodyLimit) {
            log.warn("内容适配：正文超长({} > {})，已截断 (flowId={})",
                    adaptedBody.length(), minBodyLimit, flow.getId());
            adaptedBody = adaptedBody.substring(0, Math.max(0, minBodyLimit));
        }

        PublishFlowDTO dto = new PublishFlowDTO();
        dto.setTitle(adaptedTitle);
        dto.setBody(adaptedBody);
        dto.setMediaUrls(parseStringList(flow.getMediaUrls()));
        dto.setPlatforms(platforms);
        dto.setScheduledAt(flow.getScheduledAt());
        return dto;
    }

    private void applyResults(Long flowId, List<PublishResultVO> results) {
        if (results == null || results.isEmpty()) {
            return;
        }
        for (PublishResultVO r : results) {
            String platform = r.getPlatform();
            if (!StringUtils.hasText(platform)) {
                continue;
            }
            String status = PublishStatusResolver.mapAitoEarnStatus(r.getStatus());
            PublishRecord update = new PublishRecord();
            update.setStatus(status);
            update.setPostUrl(r.getPostUrl());
            update.setError(r.getError());
            PublishRecord exist = findRecord(flowId, platform);
            if (exist != null) {
                update.setId(exist.getId());
                publishRecordMapper.updateById(update);
            } else {
                update.setFlowId(flowId);
                update.setPlatform(platform);
                publishRecordMapper.insert(update);
            }
        }
    }

    private PublishRecord findRecord(Long flowId, String platform) {
        return publishRecordMapper.selectOne(new LambdaQueryWrapper<PublishRecord>()
                .eq(PublishRecord::getFlowId, flowId)
                .eq(PublishRecord::getPlatform, platform)
                .orderByDesc(PublishRecord::getId)
                .last("LIMIT 1"));
    }

    private void markAllFailed(Long flowId, List<String> platforms, String errorMessage) {
        String reason = trimTo(errorMessage, 65000);
        for (String platform : platforms) {
            PublishRecord exist = findRecord(flowId, platform);
            if (exist != null) {
                PublishRecord update = new PublishRecord();
                update.setId(exist.getId());
                update.setStatus("failed");
                update.setError(reason);
                publishRecordMapper.updateById(update);
            }
        }
    }

    private List<PublishRecord> loadRecords(Long flowId) {
        LambdaQueryWrapper<PublishRecord> wrapper = new LambdaQueryWrapper<PublishRecord>()
                .eq(PublishRecord::getFlowId, flowId)
                .orderByAsc(PublishRecord::getId);
        List<PublishRecord> records = publishRecordMapper.selectList(wrapper);
        return records == null ? Collections.emptyList() : records;
    }

    private PublishFlowVO toFlowVO(PublishFlow flow, List<PublishRecord> records) {
        PublishFlowVO vo = new PublishFlowVO();
        vo.setId(flow.getId());
        vo.setTitle(flow.getTitle());
        vo.setBody(flow.getBody());
        vo.setMediaUrls(parseStringList(flow.getMediaUrls()));
        vo.setPlatforms(parseStringList(flow.getPlatforms()));
        vo.setScheduledAt(flow.getScheduledAt());
        vo.setStatus(flow.getStatus());
        vo.setAuditStatus(flow.getAuditStatus());
        vo.setGenTaskId(flow.getGenTaskId());
        vo.setTemplateId(flow.getTemplateId());
        vo.setBrandId(flow.getBrandId());
        vo.setAttemptCount(flow.getAttemptCount());
        vo.setLastError(flow.getLastError());
        vo.setCreatedAt(flow.getCreatedAt());
        List<PublishFlowVO.PublishRecordVO> recordVOs = new ArrayList<>();
        if (records != null) {
            for (PublishRecord r : records) {
                PublishFlowVO.PublishRecordVO rv = new PublishFlowVO.PublishRecordVO();
                rv.setId(r.getId());
                rv.setPlatform(r.getPlatform());
                rv.setStatus(r.getStatus());
                rv.setPostUrl(r.getPostUrl());
                rv.setPostId(r.getPostId());
                rv.setError(r.getError());
                recordVOs.add(rv);
            }
        }
        vo.setRecords(recordVOs);
        return vo;
    }

    private String trimTo(String s, int maxLen) {
        if (s == null) {
            return null;
        }
        return s.length() <= maxLen ? s : s.substring(0, maxLen);
    }
}
