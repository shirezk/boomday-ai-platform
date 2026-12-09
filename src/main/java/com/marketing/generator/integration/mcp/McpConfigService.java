package com.marketing.generator.integration.mcp;

import cn.hutool.json.JSONUtil;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.marketing.generator.common.AesUtil;
import com.marketing.generator.common.BusinessException;
import com.marketing.generator.dto.McpConfigDTO;
import com.marketing.generator.mapper.McpConfigMapper;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * AiToEarn MCP 集成配置服务。
 * <p>
 * MCP 接入属于平台级配置（user_id = 0），所有管理员共享同一份配置，
 * 避免切换管理员后配置丢失；工具启停开关以 enabled_tools JSON 落库。
 */
@Service
public class McpConfigService extends ServiceImpl<McpConfigMapper, McpConfig> {

    /** 平台级配置的固定 user_id，与用户级配置区分。 */
    private static final long PLATFORM_USER_ID = 0L;

    private final McpClient mcpClient;
    private final AesUtil aesUtil;

    public McpConfigService(McpClient mcpClient, AesUtil aesUtil) {
        this.mcpClient = mcpClient;
        this.aesUtil = aesUtil;
    }

    /**
     * 保存(或更新)平台级 MCP 配置。API Key 留空表示沿用已保存的密钥。
     */
    public Long save(McpConfigDTO dto) {
        McpConfig existing = findPlatformConfig();
        if (existing == null) {
            if (!StringUtils.hasText(dto.getApiKey())) {
                throw new BusinessException(400, "首次配置必须填写 API Key");
            }
            McpConfig entity = new McpConfig();
            entity.setUserId(PLATFORM_USER_ID);
            entity.setMcpUrl(dto.getMcpUrl());
            entity.setSseUrl(dto.getSseUrl());
            entity.setApiKey(aesUtil.encrypt(dto.getApiKey()));
            baseMapper.insert(entity);
            return entity.getId();
        }
        existing.setMcpUrl(dto.getMcpUrl());
        existing.setSseUrl(dto.getSseUrl());
        if (StringUtils.hasText(dto.getApiKey())) {
            existing.setApiKey(aesUtil.encrypt(dto.getApiKey()));
        }
        baseMapper.updateById(existing);
        return existing.getId();
    }

    /**
     * 测试平台配置的连通性, 同时返回可用工具列表。
     */
    public McpClient.TestResult test() {
        McpConfig cfg = requirePlatformConfig();
        String apiKey = aesUtil.decrypt(cfg.getApiKey());
        return mcpClient.testConnection(cfg.getMcpUrl(), apiKey);
    }

    /**
     * 列出平台配置下 MCP 服务提供的所有工具能力，并合并本地启停状态。
     */
    public List<McpTool> listTools() {
        McpConfig cfg = requirePlatformConfig();
        String apiKey = aesUtil.decrypt(cfg.getApiKey());
        List<McpTool> remote = mcpClient.listTools(cfg.getMcpUrl(), apiKey);
        return mergeEnabledState(cfg, remote);
    }

    /**
     * 保存工具启停状态（平台级）。
     */
    public void saveEnabledTools(List<McpTool> tools) {
        McpConfig cfg = requirePlatformConfig();
        List<McpTool> normalized = new ArrayList<>();
        if (tools != null) {
            for (McpTool tool : tools) {
                if (tool == null || !StringUtils.hasText(tool.getName())) {
                    continue;
                }
                McpTool item = new McpTool();
                item.setName(tool.getName().trim());
                item.setDescription(tool.getDescription());
                item.setEnabled(tool.getEnabled() != null && tool.getEnabled() == 1 ? 1 : 0);
                normalized.add(item);
            }
        }
        cfg.setEnabledTools(JSONUtil.toJsonStr(normalized));
        baseMapper.updateById(cfg);
    }

    /**
     * 调用平台配置下的 MCP 工具。
     */
    public String callTool(String toolName, Map<String, Object> args) {
        McpConfig cfg = requirePlatformConfig();
        String apiKey = aesUtil.decrypt(cfg.getApiKey());
        return mcpClient.callTool(cfg.getMcpUrl(), apiKey, toolName, args);
    }

    /**
     * 获取平台级配置(可能为 null)。
     */
    public McpConfig getPlatformConfig() {
        return findPlatformConfig();
    }

    private McpConfig requirePlatformConfig() {
        McpConfig cfg = getPlatformConfig();
        if (cfg == null) {
            throw new BusinessException(404, "尚未配置 MCP 服务,请先保存配置");
        }
        return cfg;
    }

    private McpConfig findPlatformConfig() {
        LambdaQueryWrapper<McpConfig> wrapper = new LambdaQueryWrapper<>();
        wrapper.eq(McpConfig::getUserId, PLATFORM_USER_ID);
        McpConfig cfg = baseMapper.selectOne(wrapper);
        if (cfg != null) {
            return cfg;
        }
        // 兼容历史数据：把最早创建的管理员个人配置迁移为平台级配置
        LambdaQueryWrapper<McpConfig> legacy = new LambdaQueryWrapper<>();
        legacy.orderByAsc(McpConfig::getId).last("LIMIT 1");
        McpConfig first = baseMapper.selectOne(legacy);
        if (first == null) {
            return null;
        }
        first.setUserId(PLATFORM_USER_ID);
        baseMapper.updateById(first);
        return first;
    }

    /**
     * 合并本地已启用工具状态与远端工具列表。
     */
    private List<McpTool> mergeEnabledState(McpConfig cfg, List<McpTool> remote) {
        Map<String, Integer> enabledMap = parseEnabledTools(cfg.getEnabledTools());
        if (enabledMap.isEmpty() || remote == null) {
            return remote == null ? Collections.emptyList() : remote;
        }
        for (McpTool tool : remote) {
            Integer state = enabledMap.get(tool.getName());
            if (state != null) {
                tool.setEnabled(state);
            }
        }
        return remote;
    }

    private Map<String, Integer> parseEnabledTools(String json) {
        if (json == null || json.isBlank()) {
            return Collections.emptyMap();
        }
        try {
            List<McpTool> list = JSONUtil.toList(json, McpTool.class);
            Map<String, Integer> map = new LinkedHashMap<>();
            for (McpTool t : list) {
                map.put(t.getName(), t.getEnabled() == null ? 1 : t.getEnabled());
            }
            return map;
        } catch (Exception e) {
            return Collections.emptyMap();
        }
    }
}
