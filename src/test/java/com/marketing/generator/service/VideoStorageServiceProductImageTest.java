package com.marketing.generator.service;

import com.marketing.generator.config.StorageProperties;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Base64;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 商品图作视频首帧：按目标画幅等比缩放 + 白底补边。
 */
class VideoStorageServiceProductImageTest {

    @TempDir
    Path tempDir;

    @Test
    void toInlineImage_fitsProductImageToAspect() throws Exception {
        Path imageDir = tempDir.resolve("images").resolve("20261121");
        Files.createDirectories(imageDir);
        BufferedImage source = new BufferedImage(200, 100, BufferedImage.TYPE_INT_RGB);
        ImageIO.write(source, "png", imageDir.resolve("main.png").toFile());

        StorageProperties props = new StorageProperties();
        props.setUploadDir(tempDir.toString());
        VideoStorageService service = new VideoStorageService(props);

        String inline = service.toInlineImage("/files/images/20261121/main.png", "9:16");

        assertTrue(inline.startsWith("data:image/jpeg;base64,"));
        byte[] jpeg = Base64.getDecoder().decode(inline.substring(inline.indexOf(',') + 1));
        BufferedImage fitted = ImageIO.read(new ByteArrayInputStream(jpeg));
        assertEquals(1080, fitted.getWidth());
        assertEquals(1920, fitted.getHeight());
    }

    @Test
    void isProductImageUrl_onlyAcceptsProductsDir() {
        StorageProperties props = new StorageProperties();
        props.setUploadDir(tempDir.toString());
        VideoStorageService service = new VideoStorageService(props);

        assertTrue(service.isProductImageUrl("/files/products/9/20261121/a.jpg"));
        assertFalse(service.isProductImageUrl("/files/images/20261121/a.png"));
        assertFalse(service.isProductImageUrl("https://cdn.example.com/a.jpg"));
    }
}
