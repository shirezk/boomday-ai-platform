package com.marketing.generator;

import com.marketing.generator.dto.StoredObject;
import com.marketing.generator.service.StorageService;
import com.marketing.generator.service.impl.ThumbnailServiceImpl;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.core.io.ByteArrayResource;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class ThumbnailServiceImplTest {

    @Mock
    private StorageService storageService;

    private ThumbnailServiceImpl service;

    @BeforeEach
    void setUp() {
        service = new ThumbnailServiceImpl(storageService);
    }

    private byte[] pngBytes(int width, int height) throws Exception {
        BufferedImage image = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ImageIO.write(image, "png", out);
        return out.toByteArray();
    }

    @Test
    void generate_largeImage_producesThumbnail() throws Exception {
        when(storageService.load("uploads/1.png"))
                .thenReturn(new ByteArrayResource(pngBytes(640, 480)));
        when(storageService.store(any(InputStream.class), anyString(), eq("image/jpeg"), eq("thumbnails"), anyLong()))
                .thenReturn(new StoredObject("local", "thumbnails/1.jpg", "/files/thumbnails/1.jpg", 1000L));

        StoredObject thumb = service.generate("uploads/1.png", "image/png");

        assertNotNull(thumb);
        assertEquals("thumbnails/1.jpg", thumb.getObjectKey());
        verify(storageService).store(any(InputStream.class), anyString(), eq("image/jpeg"), eq("thumbnails"), anyLong());
    }

    @Test
    void generate_smallImage_returnsNull() throws Exception {
        when(storageService.load("uploads/2.png"))
                .thenReturn(new ByteArrayResource(pngBytes(100, 100)));

        assertNull(service.generate("uploads/2.png", "image/png"));
        verify(storageService, never()).store(any(InputStream.class), anyString(), anyString(), anyString(), anyLong());
    }

    @Test
    void generate_nonImageContentType_returnsNull() {
        assertNull(service.generate("uploads/3.pdf", "application/pdf"));
    }

    @Test
    void generate_gif_returnsNull() {
        assertNull(service.generate("uploads/4.gif", "image/gif"));
    }

    @Test
    void generate_decodeFailure_returnsNull() throws Exception {
        when(storageService.load("uploads/5.png"))
                .thenReturn(new ByteArrayResource("not-an-image".getBytes()));

        assertNull(service.generate("uploads/5.png", "image/png"));
    }
}
