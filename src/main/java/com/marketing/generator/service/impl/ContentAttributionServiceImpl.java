package com.marketing.generator.service.impl;

import com.marketing.generator.common.BusinessException;
import com.marketing.generator.dto.AttributionEventRequest;
import com.marketing.generator.entity.ContentAttributionEvent;
import com.marketing.generator.entity.PublishFlow;
import com.marketing.generator.entity.PublishRecord;
import com.marketing.generator.mapper.ContentAttributionEventMapper;
import com.marketing.generator.mapper.PublishFlowMapper;
import com.marketing.generator.mapper.PublishRecordMapper;
import com.marketing.generator.service.ContentAttributionService;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.time.LocalDateTime;

@Service
public class ContentAttributionServiceImpl implements ContentAttributionService {

    private static final String TYPE_CLICK = "click";
    private static final String TYPE_CONVERSION = "conversion";

    private final ContentAttributionEventMapper eventMapper;
    private final PublishFlowMapper publishFlowMapper;
    private final PublishRecordMapper publishRecordMapper;

    public ContentAttributionServiceImpl(ContentAttributionEventMapper eventMapper,
                                         PublishFlowMapper publishFlowMapper,
                                         PublishRecordMapper publishRecordMapper) {
        this.eventMapper = eventMapper;
        this.publishFlowMapper = publishFlowMapper;
        this.publishRecordMapper = publishRecordMapper;
    }

    @Override
    public void report(AttributionEventRequest request, String ip, String userAgent) {
        String eventType = StringUtils.hasText(request.getEventType())
                ? request.getEventType().trim().toLowerCase() : TYPE_CLICK;
        if (!TYPE_CLICK.equals(eventType) && !TYPE_CONVERSION.equals(eventType)) {
            throw new BusinessException(400, "事件类型仅支持 click/conversion");
        }
        if (request.getPublishRecordId() == null && request.getFlowId() == null
                && !StringUtils.hasText(request.getLandingPage())
                && !StringUtils.hasText(request.getUtmSource())) {
            throw new BusinessException(400, "至少需要提供 publishRecordId/flowId/landingPage/utmSource 之一");
        }

        ContentAttributionEvent event = new ContentAttributionEvent();
        event.setPublishRecordId(request.getPublishRecordId());
        event.setFlowId(request.getFlowId());
        event.setPlatform(request.getPlatform());
        event.setEventType(eventType);
        event.setUtmSource(request.getUtmSource());
        event.setUtmMedium(request.getUtmMedium());
        event.setUtmCampaign(request.getUtmCampaign());
        event.setLandingPage(request.getLandingPage());
        event.setOrderNo(request.getOrderNo());
        event.setIp(ip);
        event.setUserAgent(truncate(userAgent, 500));
        event.setOccurredAt(LocalDateTime.now());

        PublishFlow flow = resolveFlow(request);
        if (flow != null) {
            event.setFlowId(flow.getId());
            event.setUserId(flow.getUserId());
            event.setWorkspaceId(flow.getWorkspaceId());
            if (!StringUtils.hasText(event.getPlatform())) {
                event.setPlatform(flow.getPlatforms() != null && flow.getPlatforms().contains(",")
                        ? null : flow.getPlatforms());
            }
        }
        if (!StringUtils.hasText(event.getPlatform()) && request.getPublishRecordId() != null) {
            PublishRecord record = publishRecordMapper.selectById(request.getPublishRecordId());
            if (record != null && StringUtils.hasText(record.getPlatform())) {
                event.setPlatform(record.getPlatform());
            }
        }
        eventMapper.insert(event);
    }

    private PublishFlow resolveFlow(AttributionEventRequest request) {
        if (request.getFlowId() != null) {
            return publishFlowMapper.selectById(request.getFlowId());
        }
        if (request.getPublishRecordId() != null) {
            PublishRecord record = publishRecordMapper.selectById(request.getPublishRecordId());
            if (record != null && record.getFlowId() != null) {
                return publishFlowMapper.selectById(record.getFlowId());
            }
        }
        return null;
    }

    private String truncate(String value, int max) {
        if (value == null || value.length() <= max) {
            return value;
        }
        return value.substring(0, max);
    }
}
