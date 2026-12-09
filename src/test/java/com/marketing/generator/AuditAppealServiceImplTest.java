package com.marketing.generator;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.marketing.generator.common.BusinessException;
import com.marketing.generator.dto.AuditAppealPageQuery;
import com.marketing.generator.dto.AuditAppealSubmitRequest;
import com.marketing.generator.entity.AuditAppeal;
import com.marketing.generator.entity.AuditRecord;
import com.marketing.generator.mapper.AuditAppealMapper;
import com.marketing.generator.mapper.AuditRecordMapper;
import com.marketing.generator.service.NotificationService;
import com.marketing.generator.service.impl.AuditAppealServiceImpl;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class AuditAppealServiceImplTest {

    @Mock
    private AuditAppealMapper appealMapper;
    @Mock
    private AuditRecordMapper auditRecordMapper;
    @Mock
    private NotificationService notificationService;

    private AuditAppealServiceImpl service;

    @BeforeAll
    static void initTableInfo() {
        MybatisConfiguration cfg = new MybatisConfiguration();
        MapperBuilderAssistant assistant = new MapperBuilderAssistant(cfg, "");
        assistant.setCurrentNamespace("test");
        TableInfoHelper.initTableInfo(assistant, AuditAppeal.class);
    }

    @BeforeEach
    void setUp() {
        service = new AuditAppealServiceImpl(appealMapper, auditRecordMapper, notificationService);
    }

    private AuditRecord record(Long id, Long userId, String status) {
        AuditRecord r = new AuditRecord();
        r.setId(id);
        r.setUserId(userId);
        r.setStatus(status);
        return r;
    }

    private AuditAppealSubmitRequest request(Long recordId, String reason) {
        AuditAppealSubmitRequest req = new AuditAppealSubmitRequest();
        req.setAuditRecordId(recordId);
        req.setReason(reason);
        return req;
    }

    @Test
    void submit_success_createsPendingAppeal() {
        when(auditRecordMapper.selectById(1L)).thenReturn(record(1L, 10L, "auto_violation"));
        when(appealMapper.insert(any(AuditAppeal.class))).thenReturn(1);

        AuditAppeal result = service.submit(10L, request(1L, "被误杀"));

        assertEquals("pending", result.getStatus());
        assertEquals(10L, result.getUserId());
        assertEquals(1L, result.getAuditRecordId());
        ArgumentCaptor<AuditAppeal> captor = ArgumentCaptor.forClass(AuditAppeal.class);
        verify(appealMapper).insert(captor.capture());
        assertEquals("被误杀", captor.getValue().getReason());
    }

    @Test
    void submit_recordNotFound_throws404() {
        when(auditRecordMapper.selectById(9L)).thenReturn(null);

        BusinessException ex = assertThrows(BusinessException.class,
                () -> service.submit(10L, request(9L, "x")));
        assertEquals(404, ex.getCode());
        verify(appealMapper, never()).insert(any());
    }

    @Test
    void submit_notOwner_throws403() {
        when(auditRecordMapper.selectById(1L)).thenReturn(record(1L, 99L, "auto_violation"));

        BusinessException ex = assertThrows(BusinessException.class,
                () -> service.submit(10L, request(1L, "x")));
        assertEquals(403, ex.getCode());
    }

    @Test
    void submit_notViolation_throws400() {
        when(auditRecordMapper.selectById(1L)).thenReturn(record(1L, 10L, "auto_passed"));

        BusinessException ex = assertThrows(BusinessException.class,
                () -> service.submit(10L, request(1L, "x")));
        assertEquals(400, ex.getCode());
    }

    @Test
    void handle_approve_marksFalseAlarmAndNotifies() {
        AuditAppeal appeal = new AuditAppeal();
        appeal.setId(5L);
        appeal.setUserId(10L);
        appeal.setStatus("pending");
        appeal.setAuditRecordId(1L);
        when(appealMapper.selectById(5L)).thenReturn(appeal);

        service.handle(5L, true, "确属误杀", 200L);

        ArgumentCaptor<AuditAppeal> appealCaptor = ArgumentCaptor.forClass(AuditAppeal.class);
        verify(appealMapper).updateById(appealCaptor.capture());
        assertEquals("approved", appealCaptor.getValue().getStatus());
        assertEquals(200L, appealCaptor.getValue().getHandlerId());

        ArgumentCaptor<AuditRecord> recordCaptor = ArgumentCaptor.forClass(AuditRecord.class);
        verify(auditRecordMapper).updateById(recordCaptor.capture());
        assertEquals("false_alarm", recordCaptor.getValue().getStatus());
        assertEquals(1L, recordCaptor.getValue().getId());

        verify(notificationService).notifyWithBiz(eq(10L), eq("audit"), anyString(), anyString(),
                eq("audit_appeal"), eq(5L));
    }

    @Test
    void handle_reject_notifiesWithoutFalseAlarm() {
        AuditAppeal appeal = new AuditAppeal();
        appeal.setId(5L);
        appeal.setUserId(10L);
        appeal.setStatus("pending");
        appeal.setAuditRecordId(1L);
        when(appealMapper.selectById(5L)).thenReturn(appeal);

        service.handle(5L, false, "证据不足", 200L);

        verify(auditRecordMapper, never()).updateById(any());
        verify(notificationService).notifyWithBiz(eq(10L), eq("audit"), anyString(), anyString(),
                eq("audit_appeal"), eq(5L));
    }

    @Test
    void handle_alreadyHandled_throws400() {
        AuditAppeal appeal = new AuditAppeal();
        appeal.setId(5L);
        appeal.setStatus("approved");
        when(appealMapper.selectById(5L)).thenReturn(appeal);

        BusinessException ex = assertThrows(BusinessException.class,
                () -> service.handle(5L, true, "x", 200L));
        assertEquals(400, ex.getCode());
        verify(notificationService, never()).notifyWithBiz(anyLong(), anyString(), anyString(), anyString(),
                anyString(), anyLong());
    }

    @Test
    void handle_notFound_throws404() {
        when(appealMapper.selectById(5L)).thenReturn(null);

        BusinessException ex = assertThrows(BusinessException.class,
                () -> service.handle(5L, true, "x", 200L));
        assertEquals(404, ex.getCode());
    }

    @Test
    void pageMy_returnsMapperPage() {
        Page<AuditAppeal> page = new Page<>(1, 10);
        when(appealMapper.selectPage(any(Page.class), any(LambdaQueryWrapper.class))).thenReturn(page);

        Page<AuditAppeal> result = service.pageMy(new AuditAppealPageQuery(), 10L);

        assertEquals(page, result);
        verify(appealMapper, times(1)).selectPage(any(Page.class), any(LambdaQueryWrapper.class));
    }
}
