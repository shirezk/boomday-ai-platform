package com.marketing.generator;

import com.marketing.generator.common.BusinessException;
import com.marketing.generator.config.LlmRateCardProperties;
import com.marketing.generator.entity.LlmCallLog;
import com.marketing.generator.entity.SysLlmModel;
import com.marketing.generator.integration.llm.LlmMessage;
import com.marketing.generator.integration.llm.LlmProvider;
import com.marketing.generator.integration.llm.LlmResult;
import com.marketing.generator.mapper.LlmCallLogMapper;
import com.marketing.generator.mapper.SysLlmModelMapper;
import com.marketing.generator.service.LlmCircuitBreaker;
import com.marketing.generator.service.LlmCostService;
import com.marketing.generator.service.LlmDispatchService;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class LlmDispatchServiceTest {

    @Mock
    private SysLlmModelMapper modelMapper;
    @Mock
    private LlmCallLogMapper callLogMapper;

    private LlmCircuitBreaker breaker;
    private AtomicInteger primaryCalls;
    private AtomicInteger fallbackCalls;
    private SimpleMeterRegistry registry;
    private LlmCostService costService;
    private LlmDispatchService service;

    @BeforeEach
    void setUp() {
        breaker = new LlmCircuitBreaker();
        primaryCalls = new AtomicInteger();
        fallbackCalls = new AtomicInteger();
        registry = new SimpleMeterRegistry();
        costService = new LlmCostService(new LlmRateCardProperties());
        LlmProvider provider = new LlmProvider() {
            @Override
            public String provider() {
                return "fake";
            }

            @Override
            public String chat(SysLlmModel model, String systemPrompt, String userPrompt) {
                if ("primary".equals(model.getCode())) {
                    primaryCalls.incrementAndGet();
                    throw new IllegalStateException("primary down");
                }
                fallbackCalls.incrementAndGet();
                return "fallback-answer";
            }
        };
        service = new LlmDispatchService(modelMapper, callLogMapper, breaker,
                registry, costService, List.of(provider));
    }

    @Test
    void fallsBackWhenPrimaryFails() {
        SysLlmModel primary = model(1L, "primary", 2L);
        SysLlmModel fallback = model(2L, "fallback", null);
        when(modelMapper.selectOne(any())).thenReturn(primary);
        when(modelMapper.selectById(2L)).thenReturn(fallback);

        String result = service.chat("primary", "sys", "user");

        assertEquals("fallback-answer", result);
        assertEquals(1, primaryCalls.get());
        assertEquals(1, fallbackCalls.get());
        verify(callLogMapper, org.mockito.Mockito.times(2)).insert(any());
        assertEquals(1.0, registry.get("marketgen.llm.requests")
                .tag("model", "primary").tag("status", "failure").counter().count(), 0.0);
        assertEquals(1.0, registry.get("marketgen.llm.requests")
                .tag("model", "fallback").tag("status", "success").counter().count(), 0.0);
    }

    @Test
    void skipsPrimaryWhenCircuitOpen() {
        SysLlmModel primary = model(1L, "primary", 2L);
        SysLlmModel fallback = model(2L, "fallback", null);
        when(modelMapper.selectOne(any())).thenReturn(primary);
        when(modelMapper.selectById(2L)).thenReturn(fallback);
        breaker.onFailure("primary");
        breaker.onFailure("primary");
        breaker.onFailure("primary");

        String result = service.chat("primary", "sys", "user");

        assertEquals("fallback-answer", result);
        assertEquals(0, primaryCalls.get());
        assertEquals(1, fallbackCalls.get());
        assertEquals(1.0, registry.get("marketgen.llm.skipped")
                .tag("model", "primary").tag("reason", "circuit_open").counter().count(), 0.0);
    }

    @Test
    void throwsWhenAllModelsFail() {
        SysLlmModel primary = model(1L, "primary", 2L);
        SysLlmModel fallback = model(2L, "fallback", null);
        when(modelMapper.selectOne(any())).thenReturn(primary);
        when(modelMapper.selectById(2L)).thenReturn(fallback);
        LlmProvider failing = new LlmProvider() {
            @Override
            public String provider() {
                return "fake";
            }

            @Override
            public String chat(SysLlmModel model, String systemPrompt, String userPrompt) {
                throw new IllegalStateException("down");
            }
        };
        service = new LlmDispatchService(modelMapper, callLogMapper, breaker,
                new SimpleMeterRegistry(), costService, List.of(failing));

        BusinessException ex = assertThrows(BusinessException.class,
                () -> service.chat("primary", "sys", "user"));
        assertTrue(ex.getMessage().contains("fallback"));
    }

    @Test
    void recordsTokensAndCostOnSuccess() {
        SysLlmModel m = model(3L, "meter", null);
        m.setPriceConfig("{\"inputPerMillion\":1.0,\"outputPerMillion\":2.0,\"currency\":\"CNY\"}");
        when(modelMapper.selectOne(any())).thenReturn(m);
        LlmProvider metered = new LlmProvider() {
            @Override
            public String provider() {
                return "fake";
            }

            @Override
            public String chat(SysLlmModel model, String systemPrompt, String userPrompt) {
                return "x";
            }

            @Override
            public LlmResult chatWithUsage(SysLlmModel model, String systemPrompt, String userPrompt) {
                return new LlmResult("hello", 100, 200, 300);
            }
        };
        service = new LlmDispatchService(modelMapper, callLogMapper, breaker,
                registry, costService, List.of(metered));

        String result = service.chat("meter", "sys", "user");

        assertEquals("hello", result);
        ArgumentCaptor<LlmCallLog> captor = ArgumentCaptor.forClass(LlmCallLog.class);
        verify(callLogMapper).insert(captor.capture());
        LlmCallLog log = captor.getValue();
        assertEquals(100, log.getPromptTokens());
        assertEquals(200, log.getCompletionTokens());
        assertEquals(300, log.getTotalTokens());
        assertEquals(0, log.getCostAmount().compareTo(new BigDecimal("0.000500")));
        assertEquals("CNY", log.getCostCurrency());
    }

    @Test
    void streamChat_emitsDeltasAndRecordsCall() {
        SysLlmModel m = model(4L, "stream", null);
        when(modelMapper.selectOne(any())).thenReturn(m);
        LlmProvider streaming = new LlmProvider() {
            @Override
            public String provider() {
                return "fake";
            }

            @Override
            public String chat(SysLlmModel model, String systemPrompt, String userPrompt) {
                return "x";
            }

            @Override
            public LlmResult streamChat(SysLlmModel model, List<LlmMessage> messages, Consumer<String> onDelta) {
                onDelta.accept("Hi");
                onDelta.accept(" there");
                return new LlmResult("Hi there", 10, 5, 15);
            }
        };
        service = new LlmDispatchService(modelMapper, callLogMapper, breaker,
                registry, costService, List.of(streaming));

        StringBuilder sb = new StringBuilder();
        LlmResult r = service.streamChat("stream",
                List.of(new LlmMessage("user", "hi")), "chatbot", sb::append);

        assertEquals("Hi there", sb.toString());
        assertEquals("Hi there", r.content());
        assertEquals(15, r.totalTokens());
        verify(callLogMapper).insert(any());
    }

    private SysLlmModel model(Long id, String code, Long fallbackId) {
        SysLlmModel model = new SysLlmModel();
        model.setId(id);
        model.setCode(code);
        model.setProvider("fake");
        model.setModelName(code + "-model");
        model.setEnabled(1);
        model.setAutoFallback(fallbackId == null ? 0 : 1);
        model.setFallbackModelId(fallbackId);
        model.setTimeoutMs(1000);
        model.setConcurrentLimit(2);
        return model;
    }
}
