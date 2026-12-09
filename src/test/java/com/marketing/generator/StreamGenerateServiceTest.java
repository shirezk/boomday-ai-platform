package com.marketing.generator;

import com.marketing.generator.common.BusinessException;
import com.marketing.generator.dto.BrandSearchSource;
import com.marketing.generator.dto.GenerateRequest;
import com.marketing.generator.dto.GenerateResult;
import com.marketing.generator.engine.PromptComposer;
import com.marketing.generator.integration.llm.LlmResult;
import com.marketing.generator.service.BrandResearchService;
import com.marketing.generator.service.GenerateFacade;
import com.marketing.generator.service.GenTaskService;
import com.marketing.generator.service.LlmDispatchService;
import com.marketing.generator.service.StreamGenerateService;
import com.marketing.generator.service.TaskRefundService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.util.List;
import java.util.function.Consumer;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class StreamGenerateServiceTest {

    @Mock
    private GenerateFacade generateFacade;
    @Mock
    private LlmDispatchService llmDispatchService;
    @Mock
    private GenTaskService genTaskService;
    @Mock
    private PromptComposer promptComposer;
    @Mock
    private TaskRefundService taskRefundService;

    private StreamGenerateService service;

    @BeforeEach
    void setUp() {
        service = new StreamGenerateService(generateFacade, llmDispatchService, genTaskService,
                promptComposer, taskRefundService);
        when(promptComposer.compose(any())).thenReturn(new String[]{"系统提示词", "用户提示词"});
    }

    private GenerateRequest request() {
        GenerateRequest req = new GenerateRequest();
        req.setBrand("花西子");
        req.setPlatform("小红书");
        req.setLlmModel("deepseek");
        req.setUserPrompt("突出夏日清爽");
        return req;
    }

    @Test
    void runStream_emitsDeltasAndMarksSuccess() {
        when(llmDispatchService.streamChat(eq("deepseek"), anyList(), eq("generate_stream"), any()))
                .thenAnswer(invocation -> {
                    Consumer<String> consumer = invocation.getArgument(3);
                    consumer.accept("你好");
                    consumer.accept("，世界");
                    return LlmResult.ofContent("你好，世界");
                });

        service.runStream(request(), new GenerateFacade.StreamPrep(7L, "deepseek"), new SseEmitter(10_000L));

        ArgumentCaptor<GenerateResult> captor = ArgumentCaptor.forClass(GenerateResult.class);
        verify(genTaskService).markSuccess(eq(7L), captor.capture());
        assertEquals("你好，世界", captor.getValue().getContent());
        assertEquals("小红书", captor.getValue().getPlatform());
    }

    @Test
    void runStream_fallsBackToResultContentWhenNoDeltas() {
        when(llmDispatchService.streamChat(anyString(), anyList(), anyString(), any()))
                .thenReturn(LlmResult.ofContent("完整内容"));

        service.runStream(request(), new GenerateFacade.StreamPrep(8L, "deepseek"), new SseEmitter(10_000L));

        ArgumentCaptor<GenerateResult> captor = ArgumentCaptor.forClass(GenerateResult.class);
        verify(genTaskService).markSuccess(eq(8L), captor.capture());
        assertEquals("完整内容", captor.getValue().getContent());
    }

    @Test
    void runStream_attachesBrandSearchSources() {
        when(llmDispatchService.streamChat(anyString(), anyList(), anyString(), any()))
                .thenReturn(LlmResult.ofContent("内容"));
        BrandSearchSource source = BrandSearchSource.builder()
                .title("来源标题")
                .url("https://example.com/a")
                .build();
        BrandResearchService.Research research = new BrandResearchService.Research(
                true, "【品牌联网信息】", List.of(source));

        service.runStream(request(), new GenerateFacade.StreamPrep(11L, "deepseek", research),
                new SseEmitter(10_000L));

        ArgumentCaptor<GenerateResult> captor = ArgumentCaptor.forClass(GenerateResult.class);
        verify(genTaskService).markSuccess(eq(11L), captor.capture());
        assertEquals(Boolean.TRUE, captor.getValue().getBrandSearchUsed());
        assertEquals(1, captor.getValue().getBrandSearchSources().size());
    }

    @Test
    void runStream_failure_marksFailedAndDoesNotThrow() {
        when(llmDispatchService.streamChat(anyString(), anyList(), anyString(), any()))
                .thenThrow(new BusinessException(500, "模型调用失败"));

        assertDoesNotThrow(() -> service.runStream(request(),
                new GenerateFacade.StreamPrep(9L, "deepseek"), new SseEmitter(10_000L)));

        verify(genTaskService).markFailed(eq(9L), eq("模型调用失败"));
    }

    @Test
    void stream_nullUser_throws401() {
        BusinessException ex = assertThrows(BusinessException.class, () -> service.stream(request(), null));
        assertEquals(401, ex.getCode());
    }

    @Test
    void stream_callsPrepareStreamAndReturnsEmitter() {
        when(generateFacade.prepareStream(any(GenerateRequest.class), eq(1L)))
                .thenReturn(new GenerateFacade.StreamPrep(10L, "deepseek"));

        SseEmitter emitter = service.stream(request(), 1L);

        assertNotNull(emitter);
        verify(generateFacade).prepareStream(any(GenerateRequest.class), eq(1L));
    }

    @Test
    void stream_propagatesBusinessExceptionFromPrepare() {
        when(generateFacade.prepareStream(any(GenerateRequest.class), eq(1L)))
                .thenThrow(new BusinessException(403, "无权限访问该功能"));

        BusinessException ex = assertThrows(BusinessException.class, () -> service.stream(request(), 1L));
        assertEquals(403, ex.getCode());
    }
}
