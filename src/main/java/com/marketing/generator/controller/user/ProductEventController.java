package com.marketing.generator.controller.user;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.marketing.generator.common.BusinessException;
import com.marketing.generator.common.Result;
import com.marketing.generator.common.SecurityUtil;
import com.marketing.generator.dto.ProductEventDTO;
import com.marketing.generator.service.ProductEventService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.ArrayList;
import java.util.List;

/**
 * C 端产品埋点上报：兼容单个对象与数组两种请求体。
 */
@Tag(name = "产品埋点")
@SecurityRequirement(name = "Bearer JWT")
@RestController
@RequestMapping("/api/user/events")
public class ProductEventController {

    private final ProductEventService productEventService;
    private final ObjectMapper objectMapper = new ObjectMapper();

    public ProductEventController(ProductEventService productEventService) {
        this.productEventService = productEventService;
    }

    @Operation(summary = "上报埋点事件", description = "支持单个事件或事件数组，批量上限 50")
    @PostMapping
    public Result<Integer> track(@RequestBody JsonNode body) {
        List<ProductEventDTO> events = normalize(body);
        return Result.success(productEventService.record(SecurityUtil.currentUserId(), events));
    }

    private List<ProductEventDTO> normalize(JsonNode body) {
        if (body == null || body.isNull()) {
            throw new BusinessException(400, "事件不能为空");
        }
        List<ProductEventDTO> events = new ArrayList<>();
        try {
            if (body.isArray()) {
                for (JsonNode node : body) {
                    events.add(objectMapper.treeToValue(node, ProductEventDTO.class));
                }
            } else if (body.isObject()) {
                events.add(objectMapper.treeToValue(body, ProductEventDTO.class));
            } else {
                throw new BusinessException(400, "请求体需为事件对象或数组");
            }
        } catch (BusinessException e) {
            throw e;
        } catch (Exception e) {
            throw new BusinessException(400, "事件格式不正确");
        }
        return events;
    }
}
