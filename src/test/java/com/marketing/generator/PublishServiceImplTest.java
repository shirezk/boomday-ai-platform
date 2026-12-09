package com.marketing.generator;

import com.marketing.generator.common.BusinessException;
import com.marketing.generator.dto.AuditRecordVO;
import com.marketing.generator.dto.aitoearn.PublishResultVO;
import com.marketing.generator.dto.publish.CreatePublishDTO;
import com.marketing.generator.entity.PublishFlow;
import com.marketing.generator.engine.PlatformConfig;
import com.marketing.generator.entity.PublishRecord;
import com.marketing.generator.entity.AitoEarnPlatformAccount;
import com.marketing.generator.integration.aitoearn.AitoEarnPublishService;
import com.marketing.generator.mapper.AitoEarnPlatformAccountMapper;
import com.marketing.generator.mapper.GenTaskMapper;
import com.marketing.generator.mapper.PublishFlowMapper;
import com.marketing.generator.mapper.PublishRecordMapper;
import com.marketing.generator.service.AuditService;
import com.marketing.generator.service.impl.PublishServiceImpl;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.transaction.PlatformTransactionManager;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class PublishServiceImplTest {

    @Mock
    private PublishFlowMapper publishFlowMapper;
    @Mock
    private PublishRecordMapper publishRecordMapper;
    @Mock
    private AitoEarnPlatformAccountMapper platformAccountMapper;
    @Mock
    private AitoEarnPublishService aitoEarnPublishService;
    @Mock
    private PlatformConfig platformConfig;
    @Mock
    private AuditService auditService;
    @Mock
    private GenTaskMapper genTaskMapper;
    @Mock
    private com.marketing.generator.service.GenTaskService genTaskService;
    @Mock
    private PlatformTransactionManager transactionManager;
    @Mock
    private com.marketing.generator.service.WorkspaceService workspaceService;
    @Mock
    private com.marketing.generator.service.TaskRefundService taskRefundService;
    @Mock
    private com.marketing.generator.service.NotificationService notificationService;

    private PublishServiceImpl service;
    private SimpleMeterRegistry registry;

    @BeforeEach
    void setUp() {
        registry = new SimpleMeterRegistry();
        service = new PublishServiceImpl(publishFlowMapper, publishRecordMapper, platformAccountMapper,
                aitoEarnPublishService, platformConfig, auditService, genTaskMapper, genTaskService,
                transactionManager, registry, workspaceService, taskRefundService, notificationService);
    }

    @Test
    void createPublish_autoPassed_insertsFlowAndRecords() {
        when(auditService.auditText(anyString(), eq(10L))).thenReturn(audit("auto_passed", 100L));
        when(publishFlowMapper.insert(any(PublishFlow.class))).thenAnswer(invocation -> {
            ((PublishFlow) invocation.getArgument(0)).setId(1L);
            return 1;
        });

        Long flowId = service.createPublish(dto(), 10L);

        assertEquals(1L, flowId);
        ArgumentCaptor<PublishFlow> flowCaptor = ArgumentCaptor.forClass(PublishFlow.class);
        verify(publishFlowMapper).insert(flowCaptor.capture());
        assertEquals("passed", flowCaptor.getValue().getAuditStatus());
        assertEquals("pending", flowCaptor.getValue().getStatus());
        ArgumentCaptor<PublishRecord> recordCaptor = ArgumentCaptor.forClass(PublishRecord.class);
        verify(publishRecordMapper, org.mockito.Mockito.times(2)).insert(recordCaptor.capture());
        assertEquals(List.of("douyin", "xiaohongshu"),
                recordCaptor.getAllValues().stream().map(PublishRecord::getPlatform).toList());
    }

    @Test
    void createPublish_pendingReview_marksAuditPending() {
        when(auditService.auditText(anyString(), eq(10L))).thenReturn(audit("pending_review", 101L));
        when(publishFlowMapper.insert(any(PublishFlow.class))).thenAnswer(invocation -> {
            ((PublishFlow) invocation.getArgument(0)).setId(2L);
            return 1;
        });

        service.createPublish(dto(), 10L);

        ArgumentCaptor<PublishFlow> flowCaptor = ArgumentCaptor.forClass(PublishFlow.class);
        verify(publishFlowMapper).insert(flowCaptor.capture());
        assertEquals("pending", flowCaptor.getValue().getAuditStatus());
    }

    @Test
    void createPublish_violation_rejectsWithoutPersisting() {
        when(auditService.auditText(anyString(), eq(10L))).thenReturn(audit("auto_violation", 102L));

        BusinessException ex = assertThrows(BusinessException.class, () -> service.createPublish(dto(), 10L));

        assertEquals(400, ex.getCode());
        verify(publishFlowMapper, never()).insert(any(PublishFlow.class));
    }

    @Test
    void executePublish_unapprovedAudit_isRejected() {
        PublishFlow flow = flow(3L, "pending", "pending", 0);
        when(publishFlowMapper.selectById(3L)).thenReturn(flow);

        BusinessException ex = assertThrows(BusinessException.class, () -> service.executePublish(3L, 10L));

        assertEquals(409, ex.getCode());
        verify(publishFlowMapper, never()).claimForExecution(anyLong(), anyString(), anyInt());
    }

    @Test
    void executePublish_partialSuccess_marksPartialSuccess() {
        PublishFlow flow = flow(4L, "pending", "passed", 0);
        PublishFlow claimed = flow(4L, "publishing", "passed", 1);
        when(publishFlowMapper.selectById(4L)).thenReturn(flow, claimed);
        when(publishFlowMapper.claimForExecution(eq(4L), anyString(), eq(1))).thenReturn(1);
        when(aitoEarnPublishService.createFlow(any(), eq(10L))).thenReturn(900L);
        when(aitoEarnPublishService.executeFlow(eq(900L), eq(10L)))
                .thenReturn(List.of(result("douyin", "success", "https://a/1"), result("xiaohongshu", "failed", null)));
        stubRecords(records("douyin", "xiaohongshu"));

        service.executePublish(4L, 10L);

        verify(publishFlowMapper).finishExecution(eq(4L), eq("partial_success"), any(), any());
        assertEquals(1.0, registry.get("marketgen.publish.flows")
                .tag("status", "partial_success").counter().count(), 0.0);
    }

    @Test
    void executePublish_allFailed_schedulesRetry() {
        PublishFlow flow = flow(5L, "pending", "passed", 0);
        PublishFlow claimed = flow(5L, "publishing", "passed", 1);
        when(publishFlowMapper.selectById(5L)).thenReturn(flow, claimed);
        when(publishFlowMapper.claimForExecution(eq(5L), anyString(), eq(1))).thenReturn(1);
        when(aitoEarnPublishService.createFlow(any(), eq(10L))).thenReturn(901L);
        when(aitoEarnPublishService.executeFlow(eq(901L), eq(10L))).thenReturn(List.of(
                result("douyin", "error", null), result("xiaohongshu", "failed", null)));
        stubRecords(records("douyin", "xiaohongshu"));

        service.executePublish(5L, 10L);

        verify(publishFlowMapper).finishExecution(eq(5L), eq("pending"),
                org.mockito.ArgumentMatchers.any(LocalDateTime.class), any());
    }

    @Test
    void executeDuePublishes_claimsDueFlow() {
        PublishFlow claimed = flow(6L, "publishing", "passed", 1);
        when(publishFlowMapper.selectDueIds(20)).thenReturn(List.of(6L));
        when(publishFlowMapper.claimForExecution(eq(6L), anyString(), eq(0))).thenReturn(1);
        when(publishFlowMapper.selectById(6L)).thenReturn(claimed);
        when(publishFlowMapper.selectExpiredLeases(20)).thenReturn(new ArrayList<>());
        when(aitoEarnPublishService.createFlow(any(), eq(10L))).thenReturn(902L);
        when(aitoEarnPublishService.executeFlow(eq(902L), eq(10L))).thenReturn(List.of(
                result("douyin", "success", "https://a/1"), result("xiaohongshu", "success", "https://a/2")));
        stubRecords(records("douyin", "xiaohongshu"));

        int processed = service.executeDuePublishes();

        assertEquals(1, processed);
        verify(publishFlowMapper).finishExecution(eq(6L), eq("completed"), any(), any());
    }

    @Test
    void cancelPublish_pending_updatesStatus() {
        when(publishFlowMapper.selectById(10L)).thenReturn(flow(10L, "pending", "passed", 0));
        when(publishFlowMapper.cancelIfPending(eq(10L), eq(10L))).thenReturn(1);

        service.cancelPublish(10L, 10L);

        verify(publishFlowMapper).cancelIfPending(10L, 10L);
    }

    @Test
    void cancelPublish_publishing_isRejected() {
        when(publishFlowMapper.selectById(11L)).thenReturn(flow(11L, "publishing", "passed", 1));

        BusinessException ex = assertThrows(BusinessException.class, () -> service.cancelPublish(11L, 10L));
        assertEquals(409, ex.getCode());
        verify(publishFlowMapper, never()).cancelIfPending(anyLong(), anyLong());
    }

    @Test
    void cancelPublish_completed_isRejected() {
        when(publishFlowMapper.selectById(12L)).thenReturn(flow(12L, "completed", "passed", 1));

        BusinessException ex = assertThrows(BusinessException.class, () -> service.cancelPublish(12L, 10L));
        assertEquals(409, ex.getCode());
        verify(publishFlowMapper, never()).cancelIfPending(anyLong(), anyLong());
    }

    @Test
    void pausePublish_pending_ok() {
        when(publishFlowMapper.selectById(20L)).thenReturn(flow(20L, "pending", "passed", 0));
        when(publishFlowMapper.pauseIfPending(eq(20L), eq(10L))).thenReturn(1);

        service.pausePublish(20L, 10L);

        verify(publishFlowMapper).pauseIfPending(20L, 10L);
    }

    @Test
    void pausePublish_paused_isRejected() {
        when(publishFlowMapper.selectById(21L)).thenReturn(flow(21L, "paused", "passed", 0));
        when(publishFlowMapper.pauseIfPending(eq(21L), eq(10L))).thenReturn(0);

        BusinessException ex = assertThrows(BusinessException.class, () -> service.pausePublish(21L, 10L));
        assertEquals(409, ex.getCode());
    }

    @Test
    void resumePublish_paused_ok() {
        when(publishFlowMapper.selectById(30L)).thenReturn(flow(30L, "paused", "passed", 0));
        when(publishFlowMapper.resumeIfPaused(eq(30L), eq(10L))).thenReturn(1);

        service.resumePublish(30L, 10L);

        verify(publishFlowMapper).resumeIfPaused(30L, 10L);
    }

    @Test
    void resumePublish_pending_isRejected() {
        when(publishFlowMapper.selectById(31L)).thenReturn(flow(31L, "pending", "passed", 0));
        when(publishFlowMapper.resumeIfPaused(eq(31L), eq(10L))).thenReturn(0);

        BusinessException ex = assertThrows(BusinessException.class, () -> service.resumePublish(31L, 10L));
        assertEquals(409, ex.getCode());
    }

    @Test
    void copyPublish_copiesContentAndAccountsAndReAudits() {
        PublishFlow source = flow(40L, "completed", "passed", 1);
        source.setTitle("原标题");
        source.setBody("原正文");
        source.setMediaUrls("[]");
        source.setTemplateId(7L);
        source.setBrandId(8L);
        source.setGenTaskId(99L);
        when(publishFlowMapper.selectById(40L)).thenReturn(source);
        PublishRecord rec = new PublishRecord();
        rec.setId(1L);
        rec.setFlowId(40L);
        rec.setPlatform("douyin");
        rec.setAccountId(50L);
        rec.setStatus("success");
        when(publishRecordMapper.selectList(any())).thenReturn(List.of(rec));
        when(platformAccountMapper.selectById(50L)).thenReturn(account(50L, 10L, "douyin", "acc_dy"));
        when(auditService.auditText(anyString(), eq(10L))).thenReturn(audit("auto_passed", 200L));
        when(publishFlowMapper.insert(any(PublishFlow.class))).thenAnswer(invocation -> {
            ((PublishFlow) invocation.getArgument(0)).setId(41L);
            return 1;
        });

        Long newId = service.copyPublish(40L, 10L);

        assertEquals(41L, newId);
        ArgumentCaptor<PublishFlow> flowCaptor = ArgumentCaptor.forClass(PublishFlow.class);
        verify(publishFlowMapper).insert(flowCaptor.capture());
        assertEquals("原标题", flowCaptor.getValue().getTitle());
        assertEquals(7L, flowCaptor.getValue().getTemplateId());
        assertEquals(8L, flowCaptor.getValue().getBrandId());
        assertEquals(99L, flowCaptor.getValue().getGenTaskId());
        ArgumentCaptor<PublishRecord> recCaptor = ArgumentCaptor.forClass(PublishRecord.class);
        verify(publishRecordMapper, org.mockito.Mockito.times(2)).insert(recCaptor.capture());
        PublishRecord copied = recCaptor.getAllValues().stream()
                .filter(r -> "douyin".equals(r.getPlatform())).findFirst().orElseThrow();
        assertEquals(50L, copied.getAccountId());
        assertEquals("douyin", copied.getPlatform());
    }

    @Test
    void createPublish_accountPlatformMismatch_isRejected() {
        when(platformAccountMapper.selectById(50L)).thenReturn(account(50L, 10L, "xiaohongshu", "acc_xhs"));

        CreatePublishDTO dto = dto();
        dto.setPlatformAccounts(Map.of("douyin", 50L));

        BusinessException ex = assertThrows(BusinessException.class, () -> service.createPublish(dto, 10L));
        assertEquals(400, ex.getCode());
        verify(publishFlowMapper, never()).insert(any(PublishFlow.class));
    }

    @Test
    void createPublish_accountOwnedByOtherUser_isRejected() {
        when(platformAccountMapper.selectById(51L)).thenReturn(account(51L, 999L, "douyin", "acc_dy"));

        CreatePublishDTO dto = dto();
        dto.setPlatformAccounts(Map.of("douyin", 51L));

        BusinessException ex = assertThrows(BusinessException.class, () -> service.createPublish(dto, 10L));
        assertEquals(403, ex.getCode());
    }

    @Test
    void createPublish_withAccount_storesAccountIdOnRecord() {
        when(platformAccountMapper.selectById(52L)).thenReturn(account(52L, 10L, "douyin", "acc_dy"));
        when(auditService.auditText(anyString(), eq(10L))).thenReturn(audit("auto_passed", 100L));
        when(publishFlowMapper.insert(any(PublishFlow.class))).thenAnswer(invocation -> {
            ((PublishFlow) invocation.getArgument(0)).setId(60L);
            return 1;
        });

        CreatePublishDTO dto = dto();
        dto.setPlatformAccounts(Map.of("douyin", 52L));
        service.createPublish(dto, 10L);

        ArgumentCaptor<PublishRecord> recCaptor = ArgumentCaptor.forClass(PublishRecord.class);
        verify(publishRecordMapper, org.mockito.Mockito.times(2)).insert(recCaptor.capture());
        PublishRecord douyinRec = recCaptor.getAllValues().stream()
                .filter(r -> "douyin".equals(r.getPlatform())).findFirst().orElseThrow();
        assertEquals(52L, douyinRec.getAccountId());
    }

    // ====== helpers ======

    private CreatePublishDTO dto() {
        CreatePublishDTO dto = new CreatePublishDTO();
        dto.setTitle("标题");
        dto.setBody("正文");
        dto.setPlatforms(List.of("douyin", "xiaohongshu"));
        return dto;
    }

    private AuditRecordVO audit(String status, Long id) {
        AuditRecordVO vo = new AuditRecordVO();
        vo.setId(id);
        vo.setStatus(status);
        vo.setRiskLevel("pass");
        vo.setRiskWords("[]");
        return vo;
    }

    private PublishFlow flow(Long id, String status, String auditStatus, int attemptCount) {
        PublishFlow flow = new PublishFlow();
        flow.setId(id);
        flow.setUserId(10L);
        flow.setStatus(status);
        flow.setAuditStatus(auditStatus);
        flow.setAttemptCount(attemptCount);
        flow.setPlatforms("[\"douyin\",\"xiaohongshu\"]");
        flow.setMediaUrls("[]");
        return flow;
    }

    private AitoEarnPlatformAccount account(Long id, Long userId, String platform, String aitoearnAccountId) {
        AitoEarnPlatformAccount a = new AitoEarnPlatformAccount();
        a.setId(id);
        a.setUserId(userId);
        a.setPlatform(platform);
        a.setAitoearnAccountId(aitoearnAccountId);
        a.setStatus("active");
        return a;
    }

    private PublishResultVO result(String platform, String status, String url) {
        PublishResultVO vo = new PublishResultVO();
        vo.setPlatform(platform);
        vo.setStatus(status);
        vo.setPostUrl(url);
        vo.setError("failed".equals(status) || "error".equals(status) ? "boom" : null);
        return vo;
    }

    private List<PublishRecord> records(String... platforms) {
        List<PublishRecord> list = new ArrayList<>();
        for (String platform : platforms) {
            PublishRecord record = new PublishRecord();
            record.setId((long) (list.size() + 1));
            record.setFlowId(0L);
            record.setPlatform(platform);
            record.setStatus("pending");
            list.add(record);
        }
        return list;
    }

    @SuppressWarnings("unchecked")
    private void stubRecords(List<PublishRecord> records) {
        java.util.concurrent.atomic.AtomicInteger index = new java.util.concurrent.atomic.AtomicInteger();
        when(publishRecordMapper.selectList(any())).thenAnswer(invocation -> new ArrayList<>(records));
        when(publishRecordMapper.selectOne(any())).thenAnswer(invocation -> {
            int i = index.getAndIncrement();
            return records.get(Math.min(i, records.size() - 1));
        });
        when(publishRecordMapper.updateById(any(PublishRecord.class))).thenAnswer(invocation -> {
            PublishRecord update = invocation.getArgument(0);
            for (PublishRecord record : records) {
                if (record.getId().equals(update.getId())) {
                    if (update.getStatus() != null) {
                        record.setStatus(update.getStatus());
                    }
                    if (update.getPostUrl() != null) {
                        record.setPostUrl(update.getPostUrl());
                    }
                    if (update.getError() != null) {
                        record.setError(update.getError());
                    }
                }
            }
            return 1;
        });
    }
}
