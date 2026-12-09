package com.marketing.generator.controller.user;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.marketing.generator.common.BusinessException;
import com.marketing.generator.common.Result;
import com.marketing.generator.common.SecurityUtil;
import com.marketing.generator.dto.MediaAssetVO;
import com.marketing.generator.dto.StoredObject;
import com.marketing.generator.service.MediaAssetService;
import com.marketing.generator.service.MediaQuotaService;
import com.marketing.generator.service.StorageService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.io.InputStream;
import java.util.Map;

@Tag(name = "媒体资产")
@SecurityRequirement(name = "Bearer JWT")
@RestController
@RequestMapping("/api/user")
public class MediaAssetController {

    private final MediaAssetService mediaAssetService;
    private final MediaQuotaService mediaQuotaService;
    private final StorageService storageService;

    public MediaAssetController(MediaAssetService mediaAssetService, MediaQuotaService mediaQuotaService,
                                StorageService storageService) {
        this.mediaAssetService = mediaAssetService;
        this.mediaQuotaService = mediaQuotaService;
        this.storageService = storageService;
    }

    @Operation(summary = "上传媒体（图片）", description = "上传图片到媒体库并返回可访问 URL，供品牌 Logo / 素材使用")
    @PostMapping("/media/upload")
    public Result<String> upload(@RequestParam("file") MultipartFile file) {
        Long userId = SecurityUtil.currentUserId();
        if (userId == null) {
            throw new BusinessException(401, "未登录");
        }
        if (file == null || file.isEmpty()) {
            throw new BusinessException(400, "请选择上传文件");
        }
        if (file.getSize() > 10 * 1024 * 1024) {
            throw new BusinessException(400, "文件大小不能超过 10MB");
        }
        String contentType = file.getContentType();
        if (contentType == null || !contentType.matches("image/(jpeg|jpg|png|gif|webp)")) {
            throw new BusinessException(400, "仅支持 jpg/jpeg/png/gif/webp 格式图片");
        }
        try (InputStream in = file.getInputStream()) {
            StoredObject stored = storageService.store(in, file.getOriginalFilename(),
                    contentType, "media/" + userId, file.getSize());
            mediaAssetService.register(userId, stored, file.getOriginalFilename(), contentType, null);
            return Result.success(stored.getUrl());
        } catch (Exception e) {
            throw new BusinessException(500, "上传失败: " + e.getMessage());
        }
    }

    @Operation(summary = "获取媒体签名URL", description = "返回带过期时间的签名访问地址，用于私有媒体访问")
    @GetMapping("/media/{id}/signed-url")
    public Result<String> signedUrl(@Parameter(description = "媒体ID") @PathVariable Long id,
                                    @Parameter(description = "有效期(秒)") @RequestParam(defaultValue = "3600") long ttl) {
        return Result.success(mediaAssetService.signedUrl(id, SecurityUtil.currentUserId(), ttl));
    }

    @Operation(summary = "B4 工作空间存储配额", description = "返回已用/配额/百分比；仅展示与告警，不拦截上传")
    @GetMapping("/media/quota")
    public Result<Map<String, Object>> quota(@Parameter(description = "工作空间ID") @RequestParam Long workspaceId) {
        return Result.success(mediaQuotaService.usage(workspaceId, SecurityUtil.currentUserId()));
    }

    @Operation(summary = "分页查询我的资产", description = "仅返回未删除的资产，支持类型筛选与名称/URL关键词搜索")
    @GetMapping("/assets")
    public Result<Page<MediaAssetVO>> pageAssets(
            @Parameter(description = "资产类型: image/video/audio/cover") @RequestParam(required = false) String assetType,
            @Parameter(description = "关键词，匹配文件名或URL") @RequestParam(required = false) String keyword,
            @Parameter(description = "页码") @RequestParam(defaultValue = "1") int page,
            @Parameter(description = "每页数量，上限100") @RequestParam(defaultValue = "20") int size) {
        Long userId = SecurityUtil.currentUserId();
        if (userId == null) {
            throw new BusinessException(401, "未登录");
        }
        return Result.success(mediaAssetService.pageAssets(userId, assetType, keyword, page, size));
    }

    @Operation(summary = "删除我的资产", description = "软删除，仅标记为已删除，不物理删除文件")
    @DeleteMapping("/assets/{id}")
    public Result<Void> deleteAsset(@Parameter(description = "资产ID") @PathVariable Long id) {
        mediaAssetService.softDelete(SecurityUtil.currentUserId(), id);
        return Result.success(null);
    }
}
