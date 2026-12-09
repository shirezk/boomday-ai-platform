package com.marketing.generator;

import com.marketing.generator.common.BusinessException;
import com.marketing.generator.entity.Workspace;
import com.marketing.generator.mapper.MediaAssetMapper;
import com.marketing.generator.mapper.WorkspaceMapper;
import com.marketing.generator.service.AlertDeliveryService;
import com.marketing.generator.service.impl.MediaQuotaServiceImpl;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.LocalDateTime;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class MediaQuotaServiceImplTest {

    @Mock
    private WorkspaceMapper workspaceMapper;
    @Mock
    private MediaAssetMapper mediaAssetMapper;
    @Mock
    private AlertDeliveryService alertDeliveryService;

    private MediaQuotaServiceImpl service;

    @BeforeEach
    void setUp() {
        service = new MediaQuotaServiceImpl(workspaceMapper, mediaAssetMapper, alertDeliveryService);
        ReflectionTestUtils.setField(service, "quotaBytes", 1000L);
    }

    private Workspace workspace(Long id, Long ownerId) {
        Workspace w = new Workspace();
        w.setId(id);
        w.setOwnerUserId(ownerId);
        return w;
    }

    @Test
    void usage_computesPercent() {
        when(workspaceMapper.selectById(1L)).thenReturn(workspace(1L, 10L));
        when(mediaAssetMapper.sumSizeByWorkspace(1L)).thenReturn(500L);

        Map<String, Object> result = service.usage(1L, 10L);

        assertEquals(500L, result.get("usedBytes"));
        assertEquals(1000L, result.get("quotaBytes"));
        assertEquals(50.0, result.get("percent"));
        assertEquals(false, result.get("exceeded"));
    }

    @Test
    void usage_notOwner_throws403() {
        when(workspaceMapper.selectById(1L)).thenReturn(workspace(1L, 10L));

        BusinessException ex = assertThrows(BusinessException.class, () -> service.usage(1L, 11L));
        assertEquals(403, ex.getCode());
    }

    @Test
    void usage_workspaceNotFound_throws404() {
        when(workspaceMapper.selectById(1L)).thenReturn(null);

        BusinessException ex = assertThrows(BusinessException.class, () -> service.usage(1L, 10L));
        assertEquals(404, ex.getCode());
    }

    @Test
    void warnIfExceeded_belowQuota_doesNotAlert() {
        when(workspaceMapper.selectById(1L)).thenReturn(workspace(1L, 10L));
        when(mediaAssetMapper.sumSizeByWorkspace(1L)).thenReturn(999L);

        service.warnIfExceeded(1L);

        verify(alertDeliveryService, never()).deliver(anyString(), anyString(), anyString(), anyString());
        verify(workspaceMapper, never()).updateById(any());
    }

    @Test
    void warnIfExceeded_atQuota_alertsAndMarksTime() {
        when(workspaceMapper.selectById(1L)).thenReturn(workspace(1L, 10L));
        when(mediaAssetMapper.sumSizeByWorkspace(1L)).thenReturn(1000L);

        service.warnIfExceeded(1L);

        verify(alertDeliveryService).deliver(eq("storage_quota"), eq("warning"), anyString(), anyString());
        ArgumentCaptor<Workspace> captor = ArgumentCaptor.forClass(Workspace.class);
        verify(workspaceMapper).updateById(captor.capture());
        assertTrue(captor.getValue().getStorageQuotaAlertedAt() != null);
    }

    @Test
    void warnIfExceeded_withinCooldown_skipsAlert() {
        Workspace w = workspace(1L, 10L);
        w.setStorageQuotaAlertedAt(LocalDateTime.now().minusHours(2));
        when(workspaceMapper.selectById(1L)).thenReturn(w);
        when(mediaAssetMapper.sumSizeByWorkspace(1L)).thenReturn(5000L);

        service.warnIfExceeded(1L);

        verify(alertDeliveryService, never()).deliver(anyString(), anyString(), anyString(), anyString());
    }

    @Test
    void warnIfExceeded_afterCooldown_alertsAgain() {
        Workspace w = workspace(1L, 10L);
        w.setStorageQuotaAlertedAt(LocalDateTime.now().minusHours(30));
        when(workspaceMapper.selectById(1L)).thenReturn(w);
        when(mediaAssetMapper.sumSizeByWorkspace(1L)).thenReturn(5000L);

        service.warnIfExceeded(1L);

        verify(alertDeliveryService).deliver(eq("storage_quota"), eq("warning"), anyString(), anyString());
    }
}
