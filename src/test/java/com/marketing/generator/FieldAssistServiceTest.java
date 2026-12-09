package com.marketing.generator;

import com.marketing.generator.dto.BrandSearchSource;
import com.marketing.generator.dto.FieldAssistRequest;
import com.marketing.generator.dto.GenerateRequest;
import com.marketing.generator.service.BrandResearchService;
import com.marketing.generator.service.FeaturePointsService;
import com.marketing.generator.service.FieldAssistService;
import com.marketing.generator.service.LlmDispatchService;
import com.marketing.generator.service.PointsService;
import com.marketing.generator.service.UserLlmService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class FieldAssistServiceTest {

    @Mock
    private LlmDispatchService llmDispatchService;
    @Mock
    private UserLlmService userLlmService;
    @Mock
    private BrandResearchService brandResearchService;
    @Mock
    private FeaturePointsService featurePointsService;
    @Mock
    private PointsService pointsService;

    private FieldAssistService service;

    @BeforeEach
    void setUp() {
        service = new FieldAssistService(llmDispatchService, userLlmService, brandResearchService,
                featurePointsService, pointsService);
        when(featurePointsService.isFeatureEnabled("marketing:generate")).thenReturn(true);
        when(featurePointsService.getCost("marketing:generate")).thenReturn(0);
        when(brandResearchService.enrich(any(GenerateRequest.class), anyLong()))
                .thenReturn(BrandResearchService.Research.EMPTY);
    }

    private FieldAssistRequest request() {
        FieldAssistRequest req = new FieldAssistRequest();
        req.setWorkflowName("小红书图文种草包");
        req.setFieldLabel("主题/产品名");
        req.setFieldType("text");
        req.setBrand("清闲");
        req.setPlatform("小红书");
        req.setLlmModel("deepseek-v4-flash");
        return req;
    }

    private String captureUserPrompt() {
        ArgumentCaptor<String> prompt = ArgumentCaptor.forClass(String.class);
        verify(llmDispatchService).chat(eq("deepseek-v4-flash"), anyString(), prompt.capture(),
                eq("field_assist"));
        return prompt.getValue();
    }

    @Test
    void assist_returnsOnlyFieldContent() {
        when(llmDispatchService.chat(anyString(), anyString(), anyString(), anyString()))
                .thenReturn("清闲人体工学椅");

        Map<String, Object> result = service.assist(request(), 1L);

        assertEquals("清闲人体工学椅", result.get("content"));
        String prompt = captureUserPrompt();
        assertTrue(prompt.contains("目标字段：主题/产品名（单行短文本）"));
        assertTrue(prompt.contains("不超过 60 字"));
    }

    @Test
    void assist_cleansMarkdownAndTruncatesToLimit() {
        when(llmDispatchService.chat(anyString(), anyString(), anyString(), anyString()))
                .thenReturn("```\n# 主题/产品名：清闲人体工学椅\n" + "x".repeat(80) + "\n```");
        FieldAssistRequest req = request();
        req.setMaxLength(20);

        Map<String, Object> result = service.assist(req, 1L);

        String content = (String) result.get("content");
        assertEquals(20, content.length());
        assertFalse(content.startsWith("#"));
    }

    @Test
    void assist_selectFieldUsesOptionsInPrompt() {
        when(llmDispatchService.chat(anyString(), anyString(), anyString(), anyString()))
                .thenReturn("职场人");
        FieldAssistRequest req = request();
        req.setFieldLabel("目标人群");
        req.setFieldType("select");
        req.setOptions(List.of("学生党", "职场人", "宝妈"));

        Map<String, Object> result = service.assist(req, 1L);

        assertEquals("职场人", result.get("content"));
        assertTrue(captureUserPrompt().contains("可选值：学生党、职场人、宝妈"));
    }

    @Test
    void assist_injectsBrandResearchIntoPrompt() {
        BrandSearchSource source = BrandSearchSource.builder()
                .title("清闲人体工学椅测评")
                .url("https://example.com/review")
                .build();
        BrandResearchService.Research research = new BrandResearchService.Research(
                true, "【品牌联网信息】\n- 清闲主打人体工学椅", List.of(source));
        when(brandResearchService.enrich(any(GenerateRequest.class), anyLong())).thenReturn(research);
        when(llmDispatchService.chat(anyString(), anyString(), anyString(), anyString()))
                .thenReturn("久坐不累的人体工学椅");

        Map<String, Object> result = service.assist(request(), 1L);

        assertEquals(true, result.get("brandSearchUsed"));
        assertEquals(1, ((List<?>) result.get("brandSearchSources")).size());
        assertTrue(captureUserPrompt().contains("清闲主打人体工学椅"));
    }

    @Test
    void assist_blankBrandUsesGenericInPrompt() {
        when(llmDispatchService.chat(anyString(), anyString(), anyString(), anyString()))
                .thenReturn("清闲人体工学椅");
        FieldAssistRequest req = request();
        req.setBrand("  ");

        service.assist(req, 1L);

        assertTrue(captureUserPrompt().contains("品牌：通用（未指定品牌）"));
    }
}
