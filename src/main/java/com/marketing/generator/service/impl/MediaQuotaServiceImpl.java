package com.marketing.generator.service.impl;

import com.marketing.generator.common.BusinessException;
import com.marketing.generator.entity.Workspace;
import com.marketing.generator.mapper.MediaAssetMapper;
import com.marketing.generator.mapper.WorkspaceMapper;
import com.marketing.generator.service.AlertDeliveryService;
import com.marketing.generator.service.MediaQuotaService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.Map;

@Service
public class MediaQuotaServiceImpl implements MediaQuotaService {

    private static final Logger log = LoggerFactory.getLogger(MediaQuotaServiceImpl.class);
    private static final int ALERT_COOLDOWN_HOURS = 24;

    private final WorkspaceMapper workspaceMapper;
    private final MediaAssetMapper mediaAssetMapper;
    private final AlertDeliveryService alertDeliveryService;

    @Value("${app.media.workspace-quota-bytes:1073741824}")
    private long quotaBytes = 1073741824L;

    public MediaQuotaServiceImpl(WorkspaceMapper workspaceMapper,
                                 MediaAssetMapper mediaAssetMapper,
                                 AlertDeliveryService alertDeliveryService) {
        this.workspaceMapper = workspaceMapper;
        this.mediaAssetMapper = mediaAssetMapper;
        this.alertDeliveryService = alertDeliveryService;
    }

    @Override
    public Map<String, Object> usage(Long workspaceId, Long userId) {
        Workspace workspace = requireWorkspace(workspaceId, userId);
        long used = usedBytes(workspaceId);
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("workspaceId", workspaceId);
        result.put("usedBytes", used);
        result.put("quotaBytes", quotaBytes);
        result.put("percent", quotaBytes <= 0 ? 0.0 : Math.round(used * 10000.0 / quotaBytes) / 100.0);
        result.put("exceeded", used >= quotaBytes);
        return result;
    }

    @Override
    public void warnIfExceeded(Long workspaceId) {
        if (workspaceId == null) {
            return;
        }
        try {
            Workspace workspace = workspaceMapper.selectById(workspaceId);
            if (workspace == null) {
                return;
            }
            long used = usedBytes(workspaceId);
            if (used < quotaBytes) {
                return;
            }
            LocalDateTime last = workspace.getStorageQuotaAlertedAt();
            if (last != null && last.isAfter(LocalDateTime.now().minusHours(ALERT_COOLDOWN_HOURS))) {
                return;
            }
            Workspace update = new Workspace();
            update.setId(workspaceId);
            update.setStorageQuotaAlertedAt(LocalDateTime.now());
            workspaceMapper.updateById(update);
            alertDeliveryService.deliver("storage_quota", "warning", "工作空间存储用量超出配额",
                    "工作空间 " + workspaceId + " 已用 " + used + " 字节，配额 " + quotaBytes
                            + " 字节；当前仅告警不拦截上传，请及时清理或扩容。");
        } catch (Exception e) {
            log.warn("[B4] 存储配额检查失败, workspaceId={}: {}", workspaceId, e.getMessage());
        }
    }

    private long usedBytes(Long workspaceId) {
        Long used = mediaAssetMapper.sumSizeByWorkspace(workspaceId);
        return used == null ? 0L : used;
    }

    private Workspace requireWorkspace(Long workspaceId, Long userId) {
        Workspace workspace = workspaceMapper.selectById(workspaceId);
        if (workspace == null) {
            throw new BusinessException(404, "工作空间不存在");
        }
        if (workspace.getOwnerUserId() != null && !workspace.getOwnerUserId().equals(userId)) {
            throw new BusinessException(403, "无权查看该工作空间配额");
        }
        return workspace;
    }
}
