package com.marketing.generator;

import com.marketing.generator.common.BusinessException;
import com.marketing.generator.dto.AttributionEventRequest;
import com.marketing.generator.entity.ContentAttributionEvent;
import com.marketing.generator.entity.PublishFlow;
import com.marketing.generator.entity.PublishRecord;
import com.marketing.generator.mapper.ContentAttributionEventMapper;
import com.marketing.generator.mapper.PublishFlowMapper;
import com.marketing.generator.mapper.PublishRecordMapper;
import com.marketing.generator.service.impl.ContentAttributionServiceImpl;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class ContentAttributionServiceImplTest {

    @Mock
    private ContentAttributionEventMapper eventMapper;
    @Mock
    private PublishFlowMapper publishFlowMapper;
    @Mock
    private PublishRecordMapper publishRecordMapper;

    private ContentAttributionServiceImpl service;

    @BeforeEach
    void setUp() {
        service = new ContentAttributionServiceImpl(eventMapper, publishFlowMapper, publishRecordMapper);
    }

    private AttributionEventRequest req() {
        AttributionEventRequest r = new AttributionEventRequest();
        r.setPublishRecordId(3L);
        return r;
    }

    @Test
    void report_defaultsToClickAndResolvesFlow() {
        PublishRecord record = new PublishRecord();
        record.setId(3L);
        record.setFlowId(2L);
        record.setPlatform("小红书");
        when(publishRecordMapper.selectById(3L)).thenReturn(record);
        PublishFlow flow = new PublishFlow();
        flow.setId(2L);
        flow.setUserId(10L);
        flow.setWorkspaceId(1L);
        flow.setPlatforms("小红书");
        when(publishFlowMapper.selectById(2L)).thenReturn(flow);

        service.report(req(), "127.0.0.1", "Mozilla/5.0");

        ArgumentCaptor<ContentAttributionEvent> captor = ArgumentCaptor.forClass(ContentAttributionEvent.class);
        verify(eventMapper).insert(captor.capture());
        ContentAttributionEvent event = captor.getValue();
        assertEquals("click", event.getEventType());
        assertEquals(2L, event.getFlowId());
        assertEquals(10L, event.getUserId());
        assertEquals(1L, event.getWorkspaceId());
        assertEquals("小红书", event.getPlatform());
        assertEquals("127.0.0.1", event.getIp());
        assertNotNull(event.getOccurredAt());
    }

    @Test
    void report_conversionWithUtm_persists() {
        AttributionEventRequest r = req();
        r.setEventType("CONVERSION");
        r.setUtmSource("douyin");
        r.setUtmMedium("cpc");
        r.setUtmCampaign("618");
        r.setLandingPage("https://example.com/landing");
        r.setOrderNo("ORDER-1");

        service.report(r, null, null);

        ArgumentCaptor<ContentAttributionEvent> captor = ArgumentCaptor.forClass(ContentAttributionEvent.class);
        verify(eventMapper).insert(captor.capture());
        assertEquals("conversion", captor.getValue().getEventType());
        assertEquals("douyin", captor.getValue().getUtmSource());
        assertEquals("ORDER-1", captor.getValue().getOrderNo());
    }

    @Test
    void report_utmLangingPageOnly_allowed() {
        AttributionEventRequest r = new AttributionEventRequest();
        r.setUtmSource("weibo");
        r.setLandingPage("https://example.com/x");

        service.report(r, null, null);

        verify(eventMapper).insert(org.mockito.ArgumentMatchers.any(ContentAttributionEvent.class));
    }

    @Test
    void report_invalidType_throws400() {
        AttributionEventRequest r = req();
        r.setEventType("view");

        BusinessException ex = assertThrows(BusinessException.class, () -> service.report(r, null, null));
        assertEquals(400, ex.getCode());
        verify(eventMapper, never()).insert(org.mockito.ArgumentMatchers.any(ContentAttributionEvent.class));
    }

    @Test
    void report_noLocator_throws400() {
        AttributionEventRequest r = new AttributionEventRequest();

        BusinessException ex = assertThrows(BusinessException.class, () -> service.report(r, null, null));
        assertEquals(400, ex.getCode());
    }

    @Test
    void report_longUserAgent_truncated() {
        StringBuilder ua = new StringBuilder();
        for (int i = 0; i < 600; i++) {
            ua.append('a');
        }

        service.report(req(), "1.1.1.1", ua.toString());

        ArgumentCaptor<ContentAttributionEvent> captor = ArgumentCaptor.forClass(ContentAttributionEvent.class);
        verify(eventMapper).insert(captor.capture());
        assertEquals(500, captor.getValue().getUserAgent().length());
    }
}
