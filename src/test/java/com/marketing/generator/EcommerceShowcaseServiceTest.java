package com.marketing.generator;

import com.marketing.generator.entity.EcommerceShowcaseAsset;
import com.marketing.generator.entity.SysLlmModel;
import com.marketing.generator.mapper.EcommerceShowcaseAssetMapper;
import com.marketing.generator.mapper.SysLlmModelMapper;
import com.marketing.generator.service.EcommerceShowcaseService;
import com.marketing.generator.service.ImageDispatchService;
import com.marketing.generator.service.VideoStorageService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class EcommerceShowcaseServiceTest {

    @Mock
    private EcommerceShowcaseAssetMapper assetMapper;
    @Mock
    private SysLlmModelMapper sysLlmModelMapper;
    @Mock
    private ImageDispatchService imageDispatchService;
    @Mock
    private VideoStorageService videoStorageService;

    private EcommerceShowcaseService showcaseService;

    @BeforeEach
    void setUp() {
        showcaseService = new EcommerceShowcaseService(assetMapper, sysLlmModelMapper,
                imageDispatchService, videoStorageService, Runnable::run);
    }

    private SysLlmModel imageModel(String code, String provider) {
        SysLlmModel model = new SysLlmModel();
        model.setCode(code);
        model.setProvider(provider);
        model.setModelType("image");
        model.setEnabled(1);
        return model;
    }

    @Test
    void generatesExampleImagesWithConfiguredModel() {
        when(assetMapper.selectList(any())).thenReturn(List.of());
        when(sysLlmModelMapper.selectList(any()))
                .thenReturn(List.of(imageModel("img-model", "zhipu_video")));
        when(imageDispatchService.generateImage(eq("img-model"), anyString(), anyString()))
                .thenReturn("{\"data\":{\"image_urls\":[\"https://img.example.com/1.jpg\"]}}");

        Map<String, Object> result = showcaseService.getShowcase("detail_page");

        assertEquals("detail_page", result.get("scene"));
        assertEquals(6, result.get("total"));

        ArgumentCaptor<EcommerceShowcaseAsset> captor =
                ArgumentCaptor.forClass(EcommerceShowcaseAsset.class);
        // 每个资源先写入 GENERATING，再写入 READY
        verify(assetMapper, times(12)).insert(captor.capture());
        List<EcommerceShowcaseAsset> readyAssets = captor.getAllValues().stream()
                .filter(a -> "READY".equals(a.getStatus()))
                .toList();
        assertEquals(6, readyAssets.size());
        assertTrue(readyAssets.stream()
                .allMatch(a -> "https://img.example.com/1.jpg".equals(a.getImageUrl())));
        assertEquals("img-model", readyAssets.get(0).getModelCode());
    }

    @Test
    void marksAssetsFailedWhenNoImageModelConfigured() {
        when(assetMapper.selectList(any())).thenReturn(List.of());
        when(sysLlmModelMapper.selectList(any())).thenReturn(List.of());

        showcaseService.getShowcase("detail_page");

        ArgumentCaptor<EcommerceShowcaseAsset> captor =
                ArgumentCaptor.forClass(EcommerceShowcaseAsset.class);
        verify(assetMapper, times(6)).insert(captor.capture());
        assertTrue(captor.getAllValues().stream().allMatch(a -> "FAILED".equals(a.getStatus())));
        assertTrue(captor.getAllValues().stream()
                .allMatch(a -> a.getErrorMsg() != null && a.getErrorMsg().contains("图片生成模型")));
    }
}
