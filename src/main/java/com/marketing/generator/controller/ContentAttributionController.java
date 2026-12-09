package com.marketing.generator.controller;

import com.marketing.generator.common.Result;
import com.marketing.generator.dto.AttributionEventRequest;
import com.marketing.generator.service.ContentAttributionService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * A10 归因事件上报（公开端点，供落地页/短链服务调用，不要求登录）。
 */
@Tag(name = "A10 内容归因上报")
@RestController
@RequestMapping("/api/attribution")
public class ContentAttributionController {

    private final ContentAttributionService attributionService;

    public ContentAttributionController(ContentAttributionService attributionService) {
        this.attributionService = attributionService;
    }

    @Operation(summary = "上报点击/转化事件", description = "公开接口；至少提供 publishRecordId/flowId/landingPage/utmSource 之一")
    @PostMapping("/events")
    public Result<Void> report(@RequestBody @Valid AttributionEventRequest request, HttpServletRequest servletRequest) {
        String ip = servletRequest.getHeader("X-Forwarded-For");
        if (ip == null || ip.isBlank()) {
            ip = servletRequest.getRemoteAddr();
        } else if (ip.contains(",")) {
            ip = ip.split(",")[0].trim();
        }
        attributionService.report(request, ip, servletRequest.getHeader("User-Agent"));
        return Result.success();
    }
}
