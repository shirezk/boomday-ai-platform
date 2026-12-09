package com.marketing.generator;

import com.marketing.generator.entity.SystemAlert;
import com.marketing.generator.mapper.SystemAlertMapper;
import com.marketing.generator.service.MailService;
import com.marketing.generator.service.SysConfigService;
import com.marketing.generator.service.impl.AlertDeliveryServiceImpl;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.client.RestTemplate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class AlertDeliveryServiceImplTest {

    @Mock
    private SystemAlertMapper systemAlertMapper;
    @Mock
    private SysConfigService sysConfigService;
    @Mock
    private MailService mailService;
    @Mock
    private RestTemplate restTemplate;

    private AlertDeliveryServiceImpl service;

    @BeforeEach
    void setUp() {
        service = new AlertDeliveryServiceImpl(systemAlertMapper, sysConfigService, mailService);
        ReflectionTestUtils.setField(service, "restTemplate", restTemplate);
    }

    @Test
    void deliver_persistsAlert() {
        when(systemAlertMapper.insert(any(SystemAlert.class))).thenReturn(1);

        SystemAlert alert = service.deliver("queue_backlog", "critical", "标题", "内容");

        ArgumentCaptor<SystemAlert> captor = ArgumentCaptor.forClass(SystemAlert.class);
        verify(systemAlertMapper).insert(captor.capture());
        assertEquals("queue_backlog", captor.getValue().getType());
        assertEquals("critical", captor.getValue().getLevel());
        assertEquals("active", captor.getValue().getStatus());
        assertEquals("marketgen-backend", captor.getValue().getSource());
        assertEquals("标题", alert.getTitle());
    }

    @Test
    void deliver_withoutConfigs_doesNotSendEmailOrWebhook() {
        when(sysConfigService.getString(AlertDeliveryServiceImpl.CONFIG_EMAIL_RECIPIENTS)).thenReturn(null);
        when(sysConfigService.getString(AlertDeliveryServiceImpl.CONFIG_WEBHOOK_URL)).thenReturn(null);

        service.deliver("queue_backlog", "critical", "标题", "内容");

        verify(mailService, never()).sendNotificationEmail(anyString(), anyString(), anyString());
        verify(restTemplate, never()).postForEntity(anyString(), any(), eq(String.class));
    }

    @Test
    void deliver_sendsEmailToEachRecipient() {
        when(sysConfigService.getString(AlertDeliveryServiceImpl.CONFIG_EMAIL_RECIPIENTS))
                .thenReturn("ops@example.com, dev@example.com");

        service.deliver("queue_backlog", "critical", "标题", "内容");

        verify(mailService, times(2)).sendNotificationEmail(anyString(), anyString(), anyString());
    }

    @Test
    void deliver_postsWebhookWhenConfigured() {
        when(sysConfigService.getString(AlertDeliveryServiceImpl.CONFIG_WEBHOOK_URL))
                .thenReturn("https://hooks.example.com/marketgen");

        service.deliver("queue_backlog", "critical", "标题", "内容");

        verify(restTemplate).postForEntity(eq("https://hooks.example.com/marketgen"), any(), eq(String.class));
    }

    @Test
    void deliver_emailFailure_doesNotThrow() {
        when(sysConfigService.getString(AlertDeliveryServiceImpl.CONFIG_EMAIL_RECIPIENTS))
                .thenReturn("ops@example.com");
        doThrow(new RuntimeException("smtp down"))
                .when(mailService).sendNotificationEmail(anyString(), anyString(), anyString());

        SystemAlert alert = service.deliver("queue_backlog", "critical", "标题", "内容");

        assertEquals("标题", alert.getTitle());
    }

    @Test
    void deliver_webhookFailure_doesNotThrow() {
        when(sysConfigService.getString(AlertDeliveryServiceImpl.CONFIG_WEBHOOK_URL))
                .thenReturn("https://hooks.example.com/marketgen");
        doThrow(new RuntimeException("timeout"))
                .when(restTemplate).postForEntity(anyString(), any(), eq(String.class));

        SystemAlert alert = service.deliver("queue_backlog", "critical", "标题", "内容");

        assertEquals("标题", alert.getTitle());
    }

    @Test
    void deliver_persistFailure_returnsNullAndStillTriesDelivery() {
        when(systemAlertMapper.insert(any(SystemAlert.class))).thenThrow(new RuntimeException("db down"));
        when(sysConfigService.getString(AlertDeliveryServiceImpl.CONFIG_EMAIL_RECIPIENTS))
                .thenReturn("ops@example.com");

        SystemAlert alert = service.deliver("queue_backlog", "critical", "标题", "内容");

        assertNull(alert);
        verify(mailService).sendNotificationEmail(anyString(), anyString(), anyString());
    }
}
