package com.marketing.generator.service;

import cn.hutool.json.JSONUtil;
import com.marketing.generator.common.BusinessException;
import com.marketing.generator.dto.ProductEventDTO;
import com.marketing.generator.entity.UserProductEvent;
import com.marketing.generator.mapper.UserProductEventMapper;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 产品埋点事件写入。
 */
@Service
public class ProductEventService {

    private static final int MAX_BATCH_SIZE = 50;

    private final UserProductEventMapper userProductEventMapper;

    public ProductEventService(UserProductEventMapper userProductEventMapper) {
        this.userProductEventMapper = userProductEventMapper;
    }

    /**
     * 批量写入埋点事件；单次最多 50 条，eventName 必填。
     */
    public int record(Long userId, List<ProductEventDTO> events) {
        if (userId == null) {
            throw new BusinessException(401, "未登录");
        }
        if (events == null || events.isEmpty()) {
            throw new BusinessException(400, "事件不能为空");
        }
        if (events.size() > MAX_BATCH_SIZE) {
            throw new BusinessException(400, "单次最多上报 " + MAX_BATCH_SIZE + " 条事件");
        }
        LocalDateTime now = LocalDateTime.now();
        for (ProductEventDTO dto : events) {
            if (dto == null || !StringUtils.hasText(dto.getEventName())) {
                throw new BusinessException(400, "eventName 不能为空");
            }
        }
        int saved = 0;
        for (ProductEventDTO dto : events) {
            UserProductEvent event = new UserProductEvent();
            event.setUserId(userId);
            event.setEventName(dto.getEventName().trim());
            event.setPage(dto.getPage());
            event.setTaskId(dto.getTaskId());
            if (dto.getProperties() != null) {
                event.setProperties(JSONUtil.toJsonStr(dto.getProperties()));
            }
            event.setCreatedAt(now);
            userProductEventMapper.insert(event);
            saved++;
        }
        return saved;
    }
}
