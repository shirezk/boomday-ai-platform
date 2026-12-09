package com.marketing.generator;

import com.marketing.generator.common.BusinessException;
import com.marketing.generator.dto.GenerateRequest;
import com.marketing.generator.engine.GenerationEngine;
import com.marketing.generator.engine.HotFormatter;
import com.marketing.generator.engine.PromptRenderer;
import org.junit.jupiter.api.Test;

import java.util.Collections;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class EngineTest {

    private final GenerationEngine generationEngine = new GenerationEngine(
            null, null, null, null, Collections.emptyList(), Collections.emptyList(), null, null);

    @Test
    void testHotFormatter() {
        String raw = "{\"code\":200,\"data\":[" +
                "{\"title\":\"测试热点一\",\"hot\":\"12345\",\"url\":\"u1\"}," +
                "{\"title\":\"测试热点二\",\"hot\":\"6789\",\"url\":\"u2\"}" +
                "]}";
        String formatted = HotFormatter.format(raw, "小红书");
        assertNotNull(formatted);
        assertTrue(formatted.contains("TOP 10"), "应包含 TOP 10 标记: " + formatted);
        assertTrue(formatted.contains("1."), "应包含序号 1: " + formatted);
        assertTrue(formatted.contains("2."), "应包含序号 2: " + formatted);
        assertTrue(formatted.contains("测试热点一"), "应包含热点标题: " + formatted);
    }

    @Test
    void testPromptRenderer() {
        String result = PromptRenderer.render("hello {name}", Map.of("name", "world"));
        assertEquals("hello world", result);
    }

    @Test
    void testEngineUnsupportedPlatform() {
        GenerateRequest req = new GenerateRequest();
        req.setBrand("x");
        req.setPlatform("不存在");
        BusinessException ex = assertThrows(BusinessException.class,
                () -> generationEngine.generate(req, 1L));
        assertEquals(400, ex.getCode());
        assertTrue(ex.getMessage().contains("不支持的平台"));
    }
}
