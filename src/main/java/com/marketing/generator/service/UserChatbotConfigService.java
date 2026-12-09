package com.marketing.generator.service;

import cn.hutool.json.JSONUtil;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.marketing.generator.common.BusinessException;
import com.marketing.generator.entity.UserChatbotConfig;
import com.marketing.generator.mapper.UserChatbotConfigMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 客服配置：按用户+工作空间持久化，替代仅存 localStorage 的方案。
 */
@Service
public class UserChatbotConfigService {

    private static final int MAX_JSON_LENGTH = 64 * 1024;

    private final UserChatbotConfigMapper configMapper;
    private final WorkspaceService workspaceService;

    public UserChatbotConfigService(UserChatbotConfigMapper configMapper,
                                    WorkspaceService workspaceService) {
        this.configMapper = configMapper;
        this.workspaceService = workspaceService;
    }

    public Map<String, Object> get(Long userId) {
        if (userId == null) {
            throw new BusinessException(401, "未登录");
        }
        UserChatbotConfig config = find(userId);
        if (config == null || !StringUtils.hasText(config.getConfigJson())) {
            return new LinkedHashMap<>();
        }
        try {
            return JSONUtil.parseObj(config.getConfigJson());
        } catch (Exception e) {
            return new LinkedHashMap<>();
        }
    }

    @Transactional(rollbackFor = Exception.class)
    public void save(Long userId, Map<String, Object> body) {
        if (userId == null) {
            throw new BusinessException(401, "未登录");
        }
        if (body == null || body.isEmpty()) {
            throw new BusinessException(400, "配置不能为空");
        }
        String json = JSONUtil.toJsonStr(body);
        if (json.length() > MAX_JSON_LENGTH) {
            throw new BusinessException(400, "配置内容过大");
        }
        Long workspaceId = workspaceService.defaultWorkspaceId(userId);
        UserChatbotConfig existing = find(userId);
        LocalDateTime now = LocalDateTime.now();
        if (existing == null) {
            UserChatbotConfig config = new UserChatbotConfig();
            config.setUserId(userId);
            config.setWorkspaceId(workspaceId);
            config.setConfigJson(json);
            config.setCreatedAt(now);
            config.setUpdatedAt(now);
            configMapper.insert(config);
        } else {
            existing.setWorkspaceId(workspaceId);
            existing.setConfigJson(json);
            existing.setUpdatedAt(now);
            configMapper.updateById(existing);
        }
    }

    private UserChatbotConfig find(Long userId) {
        return configMapper.selectOne(new LambdaQueryWrapper<UserChatbotConfig>()
                .eq(UserChatbotConfig::getUserId, userId)
                .orderByDesc(UserChatbotConfig::getId)
                .last("LIMIT 1"));
    }
}
