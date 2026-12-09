package com.marketing.generator.service;

import com.baomidou.mybatisplus.core.conditions.Wrapper;
import com.marketing.generator.common.BusinessException;
import com.marketing.generator.config.StorageProperties;
import com.marketing.generator.entity.SysLlmModel;
import com.marketing.generator.integration.MinimaxMediaClient;
import com.marketing.generator.integration.VolcArkImageClient;
import com.marketing.generator.integration.ZhipuImageClient;
import com.marketing.generator.mapper.SysLlmModelMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.ArgumentCaptor;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 图片路由：智谱通道、MiniMax 本地参考图内联与错误透传。
 */
class ImageDispatchServiceTest {

    @TempDir
    Path uploadDir;

    private SysLlmModelMapper modelMapper;
    private ZhipuImageClient zhipuImageClient;
    private MinimaxMediaClient minimaxMediaClient;
    private VolcArkImageClient volcArkImageClient;
    private ImageDispatchService service;

    @BeforeEach
    void setUp() {
        modelMapper = mock(SysLlmModelMapper.class);
        zhipuImageClient = mock(ZhipuImageClient.class);
        minimaxMediaClient = mock(MinimaxMediaClient.class);
        volcArkImageClient = mock(VolcArkImageClient.class);
        StorageProperties props = new StorageProperties();
        props.setUploadDir(uploadDir.toString());
        props.setAccessPrefix("/files");
        service = new ImageDispatchService(modelMapper, minimaxMediaClient, zhipuImageClient, volcArkImageClient,
                props, new VideoStorageService(props));
    }

    @Test
    void zhipuProvider_persistsBase64Image() throws Exception {
        SysLlmModel model = new SysLlmModel();
        model.setCode("glm-image");
        model.setProvider("zhipu_video");
        model.setModelName("glm-image");
        model.setEnabled(1);
        when(modelMapper.selectOne(any(Wrapper.class))).thenReturn(model);
        when(zhipuImageClient.generateImage(anyString(), anyString(), anyString()))
                .thenReturn("{\"data\":[{\"b64_json\":\"QUJD\"}]}");
        when(zhipuImageClient.extractFirstImage(anyString()))
                .thenReturn("data:image/png;base64,QUJD");

        String url = service.generateImage("glm-image", "一只猫", "9:16");

        assertTrue(url.startsWith("/files/images/"), "应返回本地 /files 地址: " + url);
        Path file = Paths.get(uploadDir.toString(), url.substring("/files/".length()));
        assertTrue(Files.exists(file), "base64 图片应落盘: " + file);
        assertEquals(3, Files.size(file));
    }

    @Test
    void zhipuProvider_returnsRemoteUrlDirectly() {
        SysLlmModel model = new SysLlmModel();
        model.setCode("glm-image");
        model.setProvider("zhipu_video");
        model.setModelName("glm-image");
        model.setEnabled(1);
        when(modelMapper.selectOne(any(Wrapper.class))).thenReturn(model);
        when(zhipuImageClient.generateImage(anyString(), anyString(), anyString()))
                .thenReturn("{\"data\":[{\"url\":\"https://cdn/x.png\"}]}");
        when(zhipuImageClient.extractFirstImage(anyString())).thenReturn("https://cdn/x.png");

        assertEquals("https://cdn/x.png", service.generateImage("glm-image", "一只猫", "1:1"));
    }

    @Test
    void minimaxProvider_inlinesLocalReferenceImage() throws Exception {
        Path dir = uploadDir.resolve("images/20261120");
        Files.createDirectories(dir);
        BufferedImage img = new BufferedImage(4, 4, BufferedImage.TYPE_INT_RGB);
        ImageIO.write(img, "png", dir.resolve("ref.png").toFile());

        SysLlmModel model = new SysLlmModel();
        model.setCode("minimax-image");
        model.setProvider("minimax_image");
        model.setModelName("image-01");
        model.setEnabled(1);
        when(modelMapper.selectOne(any(Wrapper.class))).thenReturn(model);
        when(minimaxMediaClient.generateImage(anyString(), any(), anyString()))
                .thenReturn("{\"data\":[{\"url\":\"https://cdn/a.png\"}],\"base_resp\":{\"status_code\":0}}");

        String url = service.generateImage("minimax-image", "一只猫", "1:1", "/files/images/20261120/ref.png");

        assertEquals("{\"data\":[{\"url\":\"https://cdn/a.png\"}],\"base_resp\":{\"status_code\":0}}", url);
        ArgumentCaptor<String> refCaptor = ArgumentCaptor.forClass(String.class);
        verify(minimaxMediaClient).generateImage(anyString(), any(), refCaptor.capture());
        assertTrue(refCaptor.getValue().startsWith("data:image/jpeg;base64,"),
                "本地参考图应转为 base64 内联，避免 localhost 被第三方拒绝");
    }

    @Test
    void minimaxProvider_inlinesPublicDomainReferenceWhenFileExists() throws Exception {
        Path dir = uploadDir.resolve("images/20261120");
        Files.createDirectories(dir);
        ImageIO.write(new BufferedImage(4, 4, BufferedImage.TYPE_INT_RGB), "png",
                dir.resolve("ref.png").toFile());

        SysLlmModel model = new SysLlmModel();
        model.setCode("minimax-image");
        model.setProvider("minimax_image");
        model.setModelName("image-01");
        model.setEnabled(1);
        when(modelMapper.selectOne(any(Wrapper.class))).thenReturn(model);
        when(minimaxMediaClient.generateImage(anyString(), any(), anyString()))
                .thenReturn("{\"data\":[{\"url\":\"https://cdn/a.png\"}],\"base_resp\":{\"status_code\":0}}");

        service.generateImage("minimax-image", "一只猫", "1:1",
                "https://www.boomday.top/files/images/20261120/ref.png");

        ArgumentCaptor<String> refCaptor = ArgumentCaptor.forClass(String.class);
        verify(minimaxMediaClient).generateImage(anyString(), any(), refCaptor.capture());
        assertTrue(refCaptor.getValue().startsWith("data:image/jpeg;base64,"),
                "公网域名解析到内网 IP 时，本地存在文件也应优先内联");
    }

    @Test
    void minimaxProvider_whenApiRejects_throwsReadableError() {
        SysLlmModel model = new SysLlmModel();
        model.setCode("minimax-image");
        model.setProvider("minimax_image");
        model.setModelName("image-01");
        model.setEnabled(1);
        when(modelMapper.selectOne(any(Wrapper.class))).thenReturn(model);
        when(minimaxMediaClient.generateImage(anyString(), any(), any()))
                .thenReturn("{\"data\":null,\"base_resp\":{\"status_code\":1000,"
                        + "\"status_msg\":\"disallowed image url: localhost or private address not allowed\"}}");

        BusinessException e = assertThrows(BusinessException.class,
                () -> service.generateImage("minimax-image", "一只猫", "1:1", "http://localhost:8080/files/a.png"));
        assertTrue(e.getMessage().contains("disallowed image url"));
    }

    @Test
    void volcengineProvider_inlinesLocalReferenceAndReturnsRawJson() throws Exception {
        Path dir = uploadDir.resolve("images/20261123");
        Files.createDirectories(dir);
        ImageIO.write(new BufferedImage(4, 4, BufferedImage.TYPE_INT_RGB), "png", dir.resolve("ref.png").toFile());

        SysLlmModel model = new SysLlmModel();
        model.setCode("doubao-seedream-5-0-pro");
        model.setProvider("volcengine");
        model.setModelName("doubao-seedream-5-0-pro-260628");
        model.setEnabled(1);
        when(modelMapper.selectOne(any(Wrapper.class))).thenReturn(model);
        when(volcArkImageClient.generateImage(anyString(), anyString(), anyString(), anyString()))
                .thenReturn("{\"data\":[{\"url\":\"https://cdn/seedream.png\"}]}");

        String resp = service.generateImage("doubao-seedream-5-0-pro", "一只猫", "16:9",
                "/files/images/20261123/ref.png");

        assertEquals("{\"data\":[{\"url\":\"https://cdn/seedream.png\"}]}", resp);
        ArgumentCaptor<String> modelCaptor = ArgumentCaptor.forClass(String.class);
        ArgumentCaptor<String> refCaptor = ArgumentCaptor.forClass(String.class);
        verify(volcArkImageClient).generateImage(modelCaptor.capture(), anyString(), anyString(), refCaptor.capture());
        assertEquals("doubao-seedream-5-0-pro-260628", modelCaptor.getValue(),
                "应把模型编码转换为方舟 Model ID");
        assertTrue(refCaptor.getValue().startsWith("data:image/jpeg;base64,"),
                "本地参考图应转为 base64 内联，方舟无法访问 localhost");
    }

    @Test
    void unsupportedProvider_throws() {
        SysLlmModel model = new SysLlmModel();
        model.setCode("weird");
        model.setProvider("unknown_image");
        model.setModelName("x");
        model.setEnabled(1);
        when(modelMapper.selectOne(any(Wrapper.class))).thenReturn(model);

        BusinessException e = assertThrows(BusinessException.class,
                () -> service.generateImage("weird", "p", "1:1"));
        assertTrue(e.getMessage().contains("不支持的图片生成provider"));
    }
}
