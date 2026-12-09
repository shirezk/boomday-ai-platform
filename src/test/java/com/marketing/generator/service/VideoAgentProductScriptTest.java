package com.marketing.generator.service;

import com.marketing.generator.dto.VideoProductBrief;
import com.marketing.generator.dto.VideoScriptResponse;
import com.marketing.generator.entity.SysLlmModel;
import com.marketing.generator.integration.CogVideoXClient;
import com.marketing.generator.integration.MinimaxMediaClient;
import com.marketing.generator.mapper.GenTaskResultMapper;
import com.marketing.generator.mapper.SysLlmModelMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 商品模式分镜脚本：prompt 注入商品信息，并解析商品出镜标记/细节。
 */
class VideoAgentProductScriptTest {

    private SysLlmModelMapper modelMapper;
    private LlmDispatchService llmDispatchService;
    private FeaturePointsService featurePointsService;
    private VideoAgentService service;

    @BeforeEach
    void setUp() {
        modelMapper = mock(SysLlmModelMapper.class);
        llmDispatchService = mock(LlmDispatchService.class);
        featurePointsService = mock(FeaturePointsService.class);
        service = new VideoAgentService(modelMapper,
                llmDispatchService,
                mock(ImageDispatchService.class),
                mock(MinimaxMediaClient.class),
                mock(CogVideoXClient.class),
                mock(GenTaskService.class),
                featurePointsService,
                mock(GenTaskResultMapper.class));

        SysLlmModel model = new SysLlmModel();
        model.setId(3L);
        model.setCode("cogvideo");
        model.setName("CogVideoX-3");
        model.setModelName("cogvideox-3");
        model.setProvider("zhipu_video");
        model.setModelType("video");
        model.setVideoDuration(5);
        when(modelMapper.selectById(3L)).thenReturn(model);
        when(featurePointsService.getCost(anyString())).thenReturn(0);
    }

    @Test
    void analyzeTopic_withProduct_injectsProductPromptAndParsesShotFlags() {
        when(llmDispatchService.chat(eq("llm-1"), contains("电商短视频"), anyString())).thenReturn(
                "{\"title\":\"防晒实测\",\"description\":\"商品卖点展示\",\"characterSetting\":\"\","
                        + "\"shots\":[{\"shotId\":\"shot_001\",\"number\":1,\"duration\":3,"
                        + "\"scene\":\"特写\",\"productFocus\":true,\"productDetail\":\"按压泵头特写\","
                        + "\"imagePrompt\":\"close-up of sunscreen bottle\"}]}");

        VideoProductBrief brief = new VideoProductBrief();
        brief.setName("XX 防晒霜");
        brief.setSellingPoints("轻薄不油腻\nSPF50+");
        brief.setDescription("白色磨砂瓶身，金色泵头");

        VideoScriptResponse response = service.analyzeTopic(null, 3L, "夏日防晒实测", 10,
                "llm-1", null, null, null, null, brief);

        assertEquals(1, response.getShots().size());
        assertTrue(response.getShots().get(0).getProductFocus());
        assertEquals("按压泵头特写", response.getShots().get(0).getProductDetail());

        ArgumentCaptor<String> userPrompt = ArgumentCaptor.forClass(String.class);
        verify(llmDispatchService).chat(eq("llm-1"), contains("电商短视频"), userPrompt.capture());
        assertTrue(userPrompt.getValue().contains("XX 防晒霜"));
        assertTrue(userPrompt.getValue().contains("轻薄不油腻"));
        assertTrue(userPrompt.getValue().contains("白色磨砂瓶身"));
    }
}
