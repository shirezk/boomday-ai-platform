package com.marketing.generator.service.impl;

import cn.hutool.json.JSONUtil;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.marketing.generator.common.BusinessException;
import com.marketing.generator.dto.MediaAssetVO;
import com.marketing.generator.dto.StoredObject;
import com.marketing.generator.entity.GenTaskResult;
import com.marketing.generator.entity.MediaAsset;
import com.marketing.generator.mapper.MediaAssetMapper;
import com.marketing.generator.service.FileSigner;
import com.marketing.generator.service.MediaAssetService;
import com.marketing.generator.service.MediaQuotaService;
import com.marketing.generator.service.StorageService;
import com.marketing.generator.service.ThumbnailService;
import com.marketing.generator.service.WorkspaceService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.Collections;
import java.util.List;
import java.util.stream.Collectors;

@Slf4j
@Service
public class MediaAssetServiceImpl implements MediaAssetService {

    private static final int CLEAN_BATCH = 100;

    private static final int MAX_PAGE_SIZE = 100;

    private static final String EXTERNAL_STORAGE = "external";

    private final MediaAssetMapper mediaAssetMapper;
    private final StorageService storageService;
    private final FileSigner fileSigner;
    private final ThumbnailService thumbnailService;
    private final WorkspaceService workspaceService;
    private final MediaQuotaService mediaQuotaService;

    public MediaAssetServiceImpl(MediaAssetMapper mediaAssetMapper,
                                 StorageService storageService,
                                 FileSigner fileSigner,
                                 ThumbnailService thumbnailService,
                                 WorkspaceService workspaceService,
                                 MediaQuotaService mediaQuotaService) {
        this.mediaAssetMapper = mediaAssetMapper;
        this.storageService = storageService;
        this.fileSigner = fileSigner;
        this.thumbnailService = thumbnailService;
        this.workspaceService = workspaceService;
        this.mediaQuotaService = mediaQuotaService;
    }

    @Override
    public MediaAsset register(Long userId, StoredObject object, String originalName,
                               String contentType, LocalDateTime expiresAt) {
        MediaAsset asset = registerExisting(userId, object.getStorageType(), object.getObjectKey(),
                object.getUrl(), object.getSize(), expiresAt);
        // B4 补充元信息、缩略图与工作空间归属（失败不影响上传主流程）
        MediaAsset update = new MediaAsset();
        update.setId(asset.getId());
        update.setOriginalName(originalName);
        update.setContentType(contentType);
        Long workspaceId = null;
        try {
            workspaceId = workspaceService.defaultWorkspaceId(userId);
            update.setWorkspaceId(workspaceId);
        } catch (Exception e) {
            log.warn("[B4] 解析默认工作空间失败, userId={}: {}", userId, e.getMessage());
        }
        StoredObject thumb = thumbnailService.generate(object.getObjectKey(), contentType);
        if (thumb != null) {
            update.setThumbnailKey(thumb.getObjectKey());
            update.setThumbnailUrl(thumb.getUrl());
        }
        try {
            mediaAssetMapper.updateById(update);
            asset.setOriginalName(originalName);
            asset.setContentType(contentType);
            asset.setWorkspaceId(workspaceId);
            asset.setThumbnailKey(update.getThumbnailKey());
            asset.setThumbnailUrl(update.getThumbnailUrl());
        } catch (Exception e) {
            log.warn("[B4] 更新媒体元信息失败, id={}: {}", asset.getId(), e.getMessage());
        }
        if (workspaceId != null) {
            mediaQuotaService.warnIfExceeded(workspaceId);
        }
        return asset;
    }

    @Override
    public MediaAsset registerExisting(Long userId, String storageType, String objectKey,
                                       String url, Long sizeBytes, LocalDateTime expiresAt) {
        MediaAsset asset = new MediaAsset();
        asset.setUserId(userId);
        asset.setStorageType(storageType == null ? storageService.storageType() : storageType);
        asset.setObjectKey(objectKey);
        asset.setUrl(url);
        asset.setSizeBytes(sizeBytes);
        asset.setExpiresAt(expiresAt);
        asset.setStatus("active");
        asset.setAssetType("image");
        asset.setCreatedAt(LocalDateTime.now());
        asset.setUpdatedAt(LocalDateTime.now());
        mediaAssetMapper.insert(asset);
        return asset;
    }

    @Override
    public Page<MediaAssetVO> pageAssets(Long userId, String assetType, String keyword, int page, int size) {
        long current = page > 0 ? page : 1L;
        long limit = size > 0 ? Math.min(size, MAX_PAGE_SIZE) : 20L;
        LambdaQueryWrapper<MediaAsset> wrapper = new LambdaQueryWrapper<>();
        wrapper.eq(MediaAsset::getUserId, userId)
                .eq(MediaAsset::getStatus, "active");
        if (StringUtils.hasText(assetType)) {
            wrapper.eq(MediaAsset::getAssetType, assetType.trim());
        }
        if (StringUtils.hasText(keyword)) {
            String kw = keyword.trim();
            wrapper.and(w -> w.like(MediaAsset::getOriginalName, kw)
                    .or().like(MediaAsset::getUrl, kw));
        }
        wrapper.orderByDesc(MediaAsset::getId);
        Page<MediaAsset> assetPage = mediaAssetMapper.selectPage(new Page<>(current, limit), wrapper);
        Page<MediaAssetVO> voPage = new Page<>(assetPage.getCurrent(), assetPage.getSize(), assetPage.getTotal());
        List<MediaAsset> records = assetPage.getRecords();
        voPage.setRecords(records == null ? Collections.emptyList()
                : records.stream().map(MediaAssetVO::from).collect(Collectors.toList()));
        return voPage;
    }

    @Override
    public int registerTaskOutputs(Long userId, Long workspaceId, Long taskId, List<GenTaskResult> results) {
        if (userId == null || taskId == null || results == null || results.isEmpty()) {
            return 0;
        }
        int registered = 0;
        for (GenTaskResult result : results) {
            if (result == null) {
                continue;
            }
            List<String> imageUrls = parseImageUrls(result.getImageUrls());
            for (int i = 0; i < imageUrls.size(); i++) {
                registered += registerExternal(userId, workspaceId, taskId, "image", i + 1, imageUrls.get(i));
            }
            if (StringUtils.hasText(result.getVideoUrl())) {
                registered += registerExternal(userId, workspaceId, taskId, "video", 1, result.getVideoUrl());
            }
            if (StringUtils.hasText(result.getAudioUrl())) {
                registered += registerExternal(userId, workspaceId, taskId, "audio", 1, result.getAudioUrl());
            }
            if (StringUtils.hasText(result.getCoverUrl())) {
                registered += registerExternal(userId, workspaceId, taskId, "cover", 1, result.getCoverUrl());
            }
        }
        return registered;
    }

    @Override
    public void registerWorkflowArtifact(Long userId, String assetType, Long artifactId,
                                         int version, String url) {
        if (userId == null || artifactId == null || !StringUtils.hasText(url)) {
            throw new BusinessException(400, "产物缺少可收藏的媒体地址");
        }
        String type = StringUtils.hasText(assetType) ? assetType : "image";
        String objectKey = "workflow:" + artifactId + ":v" + version;
        Long exists = mediaAssetMapper.selectCount(new LambdaQueryWrapper<MediaAsset>()
                .eq(MediaAsset::getObjectKey, objectKey));
        if (exists != null && exists > 0) {
            return;
        }
        LocalDateTime now = LocalDateTime.now();
        MediaAsset asset = new MediaAsset();
        asset.setUserId(userId);
        asset.setStorageType(EXTERNAL_STORAGE);
        asset.setObjectKey(objectKey);
        asset.setUrl(url);
        asset.setOriginalName("工作流产物" + artifactId + fileSuffix(type));
        asset.setContentType(contentTypeOf(type));
        asset.setAssetType(type);
        asset.setStatus("active");
        asset.setCreatedAt(now);
        asset.setUpdatedAt(now);
        mediaAssetMapper.insert(asset);
    }

    private String fileSuffix(String assetType) {
        return switch (assetType) {
            case "video" -> ".mp4";
            case "audio" -> ".mp3";
            default -> ".jpg";
        };
    }

    @Override
    public void softDelete(Long userId, Long assetId) {
        MediaAsset asset = mediaAssetMapper.selectById(assetId);
        if (asset == null || !"active".equals(asset.getStatus())) {
            throw new BusinessException(404, "资产不存在");
        }
        if (userId == null || asset.getUserId() == null || !userId.equals(asset.getUserId())) {
            throw new BusinessException(403, "无权删除该资产");
        }
        MediaAsset update = new MediaAsset();
        update.setId(assetId);
        update.setStatus("deleted");
        update.setDeletedAt(LocalDateTime.now());
        update.setUpdatedAt(LocalDateTime.now());
        mediaAssetMapper.updateById(update);
    }

    /**
     * 登记一条外部生成结果；objectKey 固定规则保证同一任务同一产物只登记一次。
     */
    private int registerExternal(Long userId, Long workspaceId, Long taskId,
                                 String assetType, int index, String url) {
        String objectKey = EXTERNAL_STORAGE + ":" + taskId + ":" + assetType + ":" + index;
        try {
            Long exists = mediaAssetMapper.selectCount(new LambdaQueryWrapper<MediaAsset>()
                    .eq(MediaAsset::getObjectKey, objectKey));
            if (exists != null && exists > 0) {
                return 0;
            }
            LocalDateTime now = LocalDateTime.now();
            MediaAsset asset = new MediaAsset();
            asset.setUserId(userId);
            asset.setWorkspaceId(workspaceId);
            asset.setStorageType(EXTERNAL_STORAGE);
            asset.setObjectKey(objectKey);
            asset.setUrl(url);
            asset.setOriginalName(buildOriginalName(taskId, assetType, index));
            asset.setContentType(contentTypeOf(assetType));
            asset.setAssetType(assetType);
            asset.setSourceTaskId(taskId);
            asset.setStatus("active");
            asset.setCreatedAt(now);
            asset.setUpdatedAt(now);
            mediaAssetMapper.insert(asset);
            return 1;
        } catch (Exception e) {
            log.warn("[资产中心] 登记生成结果失败, taskId={}, objectKey={}: {}", taskId, objectKey, e.getMessage());
            return 0;
        }
    }

    private List<String> parseImageUrls(String raw) {
        if (!StringUtils.hasText(raw)) {
            return Collections.emptyList();
        }
        try {
            List<String> list = JSONUtil.parseArray(raw).toList(String.class);
            if (list == null || list.isEmpty()) {
                return Collections.emptyList();
            }
            return list.stream().filter(StringUtils::hasText).collect(Collectors.toList());
        } catch (Exception e) {
            log.warn("[资产中心] 解析图片URL列表失败: {}", e.getMessage());
            return Collections.emptyList();
        }
    }

    private String buildOriginalName(Long taskId, String assetType, int index) {
        String label;
        String ext;
        switch (assetType) {
            case "video":
                label = "视频";
                ext = ".mp4";
                break;
            case "audio":
                label = "音频";
                ext = ".mp3";
                break;
            case "cover":
                label = "封面";
                ext = ".jpg";
                break;
            default:
                label = "图片";
                ext = ".jpg";
                break;
        }
        String suffix = index > 1 ? String.valueOf(index) : "";
        return "任务" + taskId + label + suffix + ext;
    }

    private String contentTypeOf(String assetType) {
        switch (assetType) {
            case "video":
                return "video/mp4";
            case "audio":
                return "audio/mpeg";
            default:
                return "image/jpeg";
        }
    }

    @Override
    public String signedUrl(Long assetId, Long userId, long ttlSeconds) {
        MediaAsset asset = mediaAssetMapper.selectById(assetId);
        if (asset == null || !"active".equals(asset.getStatus())) {
            throw new BusinessException(404, "媒体不存在");
        }
        if (userId != null && asset.getUserId() != null && !userId.equals(asset.getUserId())) {
            throw new BusinessException(403, "无权访问该媒体");
        }
        long ttl = ttlSeconds > 0 ? ttlSeconds : 3600L;
        long exp = System.currentTimeMillis() / 1000 + ttl;
        String signature = fileSigner.sign(asset.getObjectKey(), exp);
        return "/api/files/signed?key=" + encode(asset.getObjectKey())
                + "&exp=" + exp + "&sig=" + encode(signature);
    }

    @Override
    public boolean verify(String objectKey, long expiresAtEpochSeconds, String signature) {
        return fileSigner.verify(objectKey, expiresAtEpochSeconds, signature);
    }

    @Override
    public int cleanupExpired() {
        List<MediaAsset> expired = mediaAssetMapper.selectList(new LambdaQueryWrapper<MediaAsset>()
                .eq(MediaAsset::getStatus, "active")
                .isNotNull(MediaAsset::getExpiresAt)
                .lt(MediaAsset::getExpiresAt, LocalDateTime.now())
                .last("LIMIT " + CLEAN_BATCH));
        if (expired == null || expired.isEmpty()) {
            return 0;
        }
        int cleaned = 0;
        for (MediaAsset asset : expired) {
            try {
                storageService.delete(asset.getObjectKey());
                MediaAsset update = new MediaAsset();
                update.setId(asset.getId());
                update.setStatus("deleted");
                update.setUpdatedAt(LocalDateTime.now());
                mediaAssetMapper.updateById(update);
                cleaned++;
            } catch (Exception e) {
                log.warn("清理媒体失败, id={}: {}", asset.getId(), e.getMessage());
            }
        }
        return cleaned;
    }

    private String encode(String value) {
        return URLEncoder.encode(value, StandardCharsets.UTF_8);
    }
}
