package com.marketing.generator.service;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.marketing.generator.dto.MediaAssetVO;
import com.marketing.generator.dto.StoredObject;
import com.marketing.generator.entity.GenTaskResult;
import com.marketing.generator.entity.MediaAsset;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 媒体资产登记、签名 URL 与生命周期清理。
 */
public interface MediaAssetService {

    MediaAsset register(Long userId, StoredObject object, String originalName,
                        String contentType, LocalDateTime expiresAt);

    MediaAsset registerExisting(Long userId, String storageType, String objectKey,
                                String url, Long sizeBytes, LocalDateTime expiresAt);

    /**
     * 分页查询当前用户的资产（仅 status=active）。
     */
    Page<MediaAssetVO> pageAssets(Long userId, String assetType, String keyword, int page, int size);

    /**
     * 将生成任务结果登记为媒体资产，已存在（同 objectKey）则跳过。
     *
     * @return 新登记数量
     */
    int registerTaskOutputs(Long userId, Long workspaceId, Long taskId, List<GenTaskResult> results);

    /**
     * 将工作流产物收藏到资产中心；同一产物版本重复收藏时幂等。
     */
    void registerWorkflowArtifact(Long userId, String assetType, Long artifactId, int version, String url);

    /**
     * 软删除资产：校验归属后标记 deleted。
     */
    void softDelete(Long userId, Long assetId);

    /**
     * 生成带签名与过期时间的访问 URL。
     */
    String signedUrl(Long assetId, Long userId, long ttlSeconds);

    boolean verify(String objectKey, long expiresAtEpochSeconds, String signature);

    /**
     * 清理过期媒体（删除文件并标记 deleted）。
     */
    int cleanupExpired();
}
