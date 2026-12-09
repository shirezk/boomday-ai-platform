package com.marketing.generator.service;

import com.marketing.generator.dto.AttributionEventRequest;

/**
 * A10 内容归因事件上报（最小切片，只落事件明细，聚合看板后续接入）。
 */
public interface ContentAttributionService {

    /**
     * 记录一次点击/转化事件。
     */
    void report(AttributionEventRequest request, String ip, String userAgent);
}
