package com.marketing.generator.service;

import com.marketing.generator.common.BusinessException;
import com.marketing.generator.config.StorageProperties;
import com.marketing.generator.dto.StoredObject;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.util.Base64;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 商品图上传：校验类型/大小、重编码 JPEG、按用户目录落盘。
 */
class ProductImageServiceTest {

    private StorageService storageService;
    private ProductImageService service;

    @BeforeEach
    void setUp() {
        storageService = mock(StorageService.class);
        StorageProperties props = new StorageProperties();
        ProductImageService productImageService = new ProductImageService(
                storageService, new VideoStorageService(props));
        service = productImageService;
    }

    @Test
    void store_whenValidImage_savesUnderUserProductDir() throws Exception {
        when(storageService.store(any(), eq("product.jpg"), eq("image/jpeg"), eq("products/9"), anyLong()))
                .thenReturn(new StoredObject("local", "products/9/20261121/a.jpg",
                        "/files/products/9/20261121/a.jpg", 100L));

        String url = service.store(9L, pngDataUrl());

        assertEquals("/files/products/9/20261121/a.jpg", url);
        verify(storageService).store(any(), eq("product.jpg"), eq("image/jpeg"), eq("products/9"), anyLong());
    }

    @Test
    void store_whenNotImageDataUrl_rejects() {
        BusinessException e = assertThrows(BusinessException.class,
                () -> service.store(9L, "https://cdn.example.com/a.jpg"));
        assertTrue(e.getMessage().contains("仅支持图片文件"));
    }

    @Test
    void store_whenExceedsFiveMegabytes_rejects() {
        String dataUrl = "data:image/jpeg;base64,"
                + Base64.getEncoder().encodeToString(new byte[5 * 1024 * 1024 + 1]);
        BusinessException e = assertThrows(BusinessException.class, () -> service.store(9L, dataUrl));
        assertTrue(e.getMessage().contains("5MB"));
    }

    @Test
    void store_whenContentBroken_rejects() {
        String dataUrl = "data:image/png;base64,"
                + Base64.getEncoder().encodeToString("not-an-image".getBytes());
        BusinessException e = assertThrows(BusinessException.class, () -> service.store(9L, dataUrl));
        assertTrue(e.getMessage().contains("解析失败"));
    }

    private String pngDataUrl() throws Exception {
        BufferedImage image = new BufferedImage(8, 8, BufferedImage.TYPE_INT_RGB);
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ImageIO.write(image, "png", out);
        return "data:image/png;base64," + Base64.getEncoder().encodeToString(out.toByteArray());
    }
}
