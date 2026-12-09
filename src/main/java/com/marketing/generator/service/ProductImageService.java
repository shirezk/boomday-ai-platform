package com.marketing.generator.service;

import com.marketing.generator.common.BusinessException;
import com.marketing.generator.dto.StoredObject;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import javax.imageio.ImageIO;
import java.io.ByteArrayInputStream;
import java.util.Base64;

/**
 * 商品图上传：前端压缩后的 dataURL 经校验、重编码为 JPEG 后落盘到 products/{userId}。
 * 只返回本系统 /files 地址，避免把任意外链写入项目。
 */
@Slf4j
@Service
public class ProductImageService {

    private static final String DATA_PREFIX = "data:image/";
    private static final long MAX_BYTES = 5 * 1024 * 1024L;

    private final StorageService storageService;
    private final VideoStorageService videoStorageService;

    public ProductImageService(StorageService storageService, VideoStorageService videoStorageService) {
        this.storageService = storageService;
        this.videoStorageService = videoStorageService;
    }

    public String store(Long userId, String dataUrl) {
        if (dataUrl == null || dataUrl.isBlank()) {
            throw new BusinessException(400, "商品图不能为空");
        }
        String raw = dataUrl.trim();
        if (!raw.startsWith(DATA_PREFIX)) {
            throw new BusinessException(400, "仅支持图片文件");
        }
        int comma = raw.indexOf(',');
        int semicolon = raw.indexOf(';');
        if (comma < 0 || semicolon < 0 || semicolon > comma || !raw.substring(0, comma).contains(";base64")) {
            throw new BusinessException(400, "图片格式不正确");
        }
        String mime = raw.substring(DATA_PREFIX.length(), semicolon).toLowerCase();
        if (!"jpeg".equals(mime) && !"jpg".equals(mime) && !"png".equals(mime) && !"webp".equals(mime)) {
            throw new BusinessException(400, "仅支持 jpg/png/webp 格式图片");
        }
        byte[] bytes;
        try {
            bytes = Base64.getDecoder().decode(raw.substring(comma + 1));
        } catch (IllegalArgumentException e) {
            throw new BusinessException(400, "图片内容解析失败");
        }
        if (bytes.length == 0) {
            throw new BusinessException(400, "图片内容为空");
        }
        if (bytes.length > MAX_BYTES) {
            throw new BusinessException(400, "图片大小不能超过5MB");
        }
        try {
            if (ImageIO.read(new ByteArrayInputStream(bytes)) == null) {
                throw new BusinessException(400, "图片解析失败，请更换图片");
            }
            byte[] jpeg = videoStorageService.toJpeg(bytes);
            if (jpeg == null) {
                throw new BusinessException(400, "图片解析失败，请更换图片");
            }
            StoredObject stored = storageService.store(new ByteArrayInputStream(jpeg), "product.jpg",
                    "image/jpeg", "products/" + userId, jpeg.length);
            return stored.getUrl();
        } catch (BusinessException e) {
            throw e;
        } catch (Exception e) {
            log.error("商品图保存失败: userId={}", userId, e);
            throw new BusinessException(500, "商品图保存失败，请稍后重试");
        }
    }
}
