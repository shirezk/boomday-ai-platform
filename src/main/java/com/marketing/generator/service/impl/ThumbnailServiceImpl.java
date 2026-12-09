package com.marketing.generator.service.impl;

import com.marketing.generator.dto.StoredObject;
import com.marketing.generator.service.StorageService;
import com.marketing.generator.service.ThumbnailService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.io.Resource;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import javax.imageio.ImageIO;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;

/**
 * B4 缩略图实现：长边缩放到 320px 后以 JPEG 存储到 thumbnails/ 目录。
 * 使用 JDK 自带 ImageIO，不引入额外图像库；解码失败仅记录日志。
 */
@Service
public class ThumbnailServiceImpl implements ThumbnailService {

    private static final Logger log = LoggerFactory.getLogger(ThumbnailServiceImpl.class);
    private static final int MAX_SIZE = 320;

    private final StorageService storageService;

    public ThumbnailServiceImpl(StorageService storageService) {
        this.storageService = storageService;
    }

    @Override
    public StoredObject generate(String objectKey, String contentType) {
        if (!StringUtils.hasText(objectKey) || contentType == null || !contentType.startsWith("image/")) {
            return null;
        }
        if (contentType.contains("gif")) {
            // 动图不做静态缩略图，避免丢失动画语义
            return null;
        }
        try {
            Resource resource = storageService.load(objectKey);
            BufferedImage source;
            try (InputStream in = resource.getInputStream()) {
                source = ImageIO.read(in);
            }
            if (source == null) {
                return null;
            }
            int width = source.getWidth();
            int height = source.getHeight();
            if (width <= MAX_SIZE && height <= MAX_SIZE) {
                return null;
            }
            double scale = (double) MAX_SIZE / Math.max(width, height);
            int targetWidth = Math.max(1, (int) Math.round(width * scale));
            int targetHeight = Math.max(1, (int) Math.round(height * scale));
            BufferedImage target = new BufferedImage(targetWidth, targetHeight, BufferedImage.TYPE_INT_RGB);
            Graphics2D graphics = target.createGraphics();
            try {
                graphics.setRenderingHint(RenderingHints.KEY_INTERPOLATION,
                        RenderingHints.VALUE_INTERPOLATION_BILINEAR);
                graphics.drawImage(source, 0, 0, targetWidth, targetHeight, null);
            } finally {
                graphics.dispose();
            }
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            ImageIO.write(target, "jpg", out);
            byte[] bytes = out.toByteArray();
            StoredObject stored = storageService.store(new ByteArrayInputStream(bytes),
                    "thumb.jpg", "image/jpeg", "thumbnails", bytes.length);
            log.info("[B4] 缩略图生成成功, key={}, thumbKey={}", objectKey, stored.getObjectKey());
            return stored;
        } catch (Exception e) {
            log.warn("[B4] 缩略图生成失败, key={}: {}", objectKey, e.getMessage());
            return null;
        }
    }
}
