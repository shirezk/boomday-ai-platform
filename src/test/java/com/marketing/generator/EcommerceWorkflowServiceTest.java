package com.marketing.generator;

import cn.hutool.json.JSONObject;
import cn.hutool.json.JSONUtil;
import com.marketing.generator.common.BusinessException;
import com.marketing.generator.dto.EcommerceWorkflowDTO.ChangeBgRequest;
import com.marketing.generator.dto.EcommerceWorkflowDTO.DetailPageModule;
import com.marketing.generator.dto.EcommerceWorkflowDTO.DetailPageRequest;
import com.marketing.generator.dto.EcommerceWorkflowDTO.MultiViewRequest;
import com.marketing.generator.dto.EcommerceWorkflowDTO.WhiteBgRequest;
import com.marketing.generator.dto.GenerateResult;
import com.marketing.generator.mapper.GenTaskResultMapper;
import com.marketing.generator.mapper.SysLlmModelMapper;
import com.marketing.generator.integration.DeepSeekClient;
import com.marketing.generator.service.EcommerceWorkflowService;
import com.marketing.generator.service.FeaturePointsService;
import com.marketing.generator.service.GenTaskService;
import com.marketing.generator.service.ImageDispatchService;
import com.marketing.generator.service.LlmDispatchService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class EcommerceWorkflowServiceTest {

    @Mock
    private SysLlmModelMapper sysLlmModelMapper;
    @Mock
    private LlmDispatchService llmDispatchService;
    @Mock
    private ImageDispatchService imageDispatchService;
    @Mock
    private GenTaskService genTaskService;
    @Mock
    private FeaturePointsService featurePointsService;
    @Mock
    private GenTaskResultMapper genTaskResultMapper;
    @Mock
    private DeepSeekClient deepSeekClient;

    private EcommerceWorkflowService service;

    @BeforeEach
    void setUp() {
        service = new EcommerceWorkflowService(sysLlmModelMapper, llmDispatchService, imageDispatchService,
                genTaskService, featurePointsService, genTaskResultMapper, deepSeekClient, Runnable::run);
        lenient().when(genTaskService.createTask(anyLong(), any())).thenReturn(100L);
        lenient().when(genTaskService.createSubTask(anyLong(), anyString(), anyString(), anyString(),
                anyLong(), anyString(), any())).thenReturn(1L, 2L, 3L, 4L, 5L, 6L, 7L, 8L);
        lenient().when(imageDispatchService.generateImage(anyString(), anyString(), anyString(), any()))
                .thenReturn("{\"data\":{\"image_urls\":[\"https://img.example.com/1.png\"]}}");
    }

    private DetailPageRequest baseDetailRequest() {
        DetailPageRequest request = new DetailPageRequest();
        request.setImages(List.of("data:image/jpeg;base64,abc"));
        request.setSellingPoints("测试商品卖点");
        request.setAspectRatio("3:4");
        request.setImageModelCode("img-model");
        return request;
    }

    private DetailPageModule module(String type, int count) {
        DetailPageModule module = new DetailPageModule();
        module.setType(type);
        module.setCount(count);
        return module;
    }

    @Test
    void detailPageRejectsEmptyModules() {
        DetailPageRequest request = baseDetailRequest();
        request.setModules(List.of());
        BusinessException ex = assertThrows(BusinessException.class,
                () -> service.submitDetailPage(1L, request));
        assertEquals(400, ex.getCode());
        assertTrue(ex.getMessage().contains("模块"));
    }

    @Test
    void detailPageRejectsOverLimitImages() {
        DetailPageRequest request = baseDetailRequest();
        request.setModules(List.of(module("hero_main", 8)));
        request.setStyleCodes(List.of("minimal", "premium"));
        BusinessException ex = assertThrows(BusinessException.class,
                () -> service.submitDetailPage(1L, request));
        assertTrue(ex.getMessage().contains("12"));
    }

    @Test
    void detailPageCreatesSubTaskPerModuleAndImage() {
        DetailPageRequest request = baseDetailRequest();
        request.setModules(List.of(module("hero_main", 1), module("selling_point", 2)));
        request.setStyleCodes(List.of("minimal"));

        Long taskId = service.submitDetailPage(1L, request);

        assertEquals(100L, taskId);
        ArgumentCaptor<String> descCaptor = ArgumentCaptor.forClass(String.class);
        verify(genTaskService, times(3)).createSubTask(anyLong(), eq("ecommerce"),
                eq("ecommerce_detail_module"), anyString(), eq(100L), descCaptor.capture(), any());
        verify(genTaskService).markSuccess(eq(100L), any(GenerateResult.class));

        JSONObject firstMeta = JSONUtil.parseObj(descCaptor.getAllValues().get(0));
        assertEquals("hero_main", firstMeta.getStr("moduleType"));
        assertEquals("首屏主视觉", firstMeta.getStr("moduleName"));
        assertEquals("minimal", firstMeta.getStr("styleKey"));
        assertEquals(0, firstMeta.getInt("sourceIndex"));
        assertTrue(firstMeta.getStr("prompt").contains("minimal clean style"));
    }

    @Test
    void detailPageCreatesOneSetPerStyle() {
        DetailPageRequest request = baseDetailRequest();
        request.setModules(List.of(module("hero_main", 1)));
        request.setStyleCodes(List.of("minimal", "premium"));

        service.submitDetailPage(1L, request);

        ArgumentCaptor<String> descCaptor = ArgumentCaptor.forClass(String.class);
        verify(genTaskService, times(2)).createSubTask(anyLong(), eq("ecommerce"),
                eq("ecommerce_detail_module"), anyString(), eq(100L), descCaptor.capture(), any());
        JSONObject first = JSONUtil.parseObj(descCaptor.getAllValues().get(0));
        JSONObject second = JSONUtil.parseObj(descCaptor.getAllValues().get(1));
        assertEquals("极简白底", first.getStr("styleName"));
        assertEquals("高级质感", second.getStr("styleName"));
        assertTrue(second.getStr("prompt").contains("premium luxury style"));
    }

    @Test
    void changeBgCreatesFourImages() {
        ChangeBgRequest request = new ChangeBgRequest();
        request.setImage("data:image/jpeg;base64,abc");
        request.setScene("home");
        request.setImageModelCode("img-model");

        service.submitChangeBg(1L, request);

        verify(genTaskService, times(4)).createSubTask(anyLong(), eq("ecommerce"),
                eq("ecommerce_change_bg_image"), anyString(), eq(100L), anyString(), any());
        verify(genTaskService).markSuccess(eq(100L), any(GenerateResult.class));
    }

    @Test
    void whiteBgCreatesOneImagePerUpload() {
        WhiteBgRequest request = new WhiteBgRequest();
        request.setImages(List.of("data:image/jpeg;base64,a", "data:image/jpeg;base64,b"));
        request.setImageModelCode("img-model");

        service.submitWhiteBg(1L, request);

        ArgumentCaptor<String> descCaptor = ArgumentCaptor.forClass(String.class);
        verify(genTaskService, times(2)).createSubTask(anyLong(), eq("ecommerce"),
                eq("ecommerce_white_bg_image"), anyString(), eq(100L), descCaptor.capture(), any());
        JSONObject first = JSONUtil.parseObj(descCaptor.getAllValues().get(0));
        JSONObject second = JSONUtil.parseObj(descCaptor.getAllValues().get(1));
        assertEquals(0, first.getInt("sourceIndex"));
        assertEquals(1, second.getInt("sourceIndex"));
        assertTrue(first.getStr("prompt").contains("pure white background"));
    }

    @Test
    void multiViewCreatesOneImagePerView() {
        MultiViewRequest request = new MultiViewRequest();
        request.setImage("data:image/jpeg;base64,abc");
        request.setViews(List.of("front", "left", "detail"));
        request.setImageModelCode("img-model");

        service.submitMultiView(1L, request);

        ArgumentCaptor<String> descCaptor = ArgumentCaptor.forClass(String.class);
        verify(genTaskService, times(3)).createSubTask(anyLong(), eq("ecommerce"),
                eq("ecommerce_multi_view_image"), anyString(), eq(100L), descCaptor.capture(), any());
        JSONObject first = JSONUtil.parseObj(descCaptor.getAllValues().get(0));
        JSONObject third = JSONUtil.parseObj(descCaptor.getAllValues().get(2));
        assertEquals("front", first.getStr("viewKey"));
        assertEquals("detail", third.getStr("viewKey"));
    }

    @Test
    void multiViewRejectsUnknownView() {
        MultiViewRequest request = new MultiViewRequest();
        request.setImage("data:image/jpeg;base64,abc");
        request.setViews(List.of("unknown"));
        request.setImageModelCode("img-model");

        BusinessException ex = assertThrows(BusinessException.class,
                () -> service.submitMultiView(1L, request));
        assertTrue(ex.getMessage().contains("视角"));
    }
}
