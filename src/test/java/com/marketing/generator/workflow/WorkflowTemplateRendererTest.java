package com.marketing.generator.workflow;

import org.junit.jupiter.api.Test;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class WorkflowTemplateRendererTest {

    @Test
    void shouldRenderInputStepAndIndex() {
        Map<String, Object> input = new LinkedHashMap<>();
        input.put("topic", "氨基酸洁面");
        Map<String, Map<String, Object>> outputs = new LinkedHashMap<>();
        outputs.put("copy", Map.of("body", "这是一段正文"));
        String result = WorkflowTemplateRenderer.render(
                "主题：${input.topic}，正文：${steps.copy.body}，第 ${index} 张",
                input, outputs, 2);
        assertEquals("主题：氨基酸洁面，正文：这是一段正文，第 2 张", result);
    }

    @Test
    void shouldReturnRawListWhenWholeTemplateIsPlaceholder() {
        Map<String, Object> input = new LinkedHashMap<>();
        input.put("images", List.of("a.png", "b.png"));
        Object value = WorkflowTemplateRenderer.renderValue(
                "${input.images}", input, Map.of(), 1);
        assertTrue(value instanceof List);
        assertEquals(2, ((List<?>) value).size());
    }

    @Test
    void shouldRenderListAsChineseJoin() {
        Map<String, Object> input = new LinkedHashMap<>();
        input.put("titles", List.of("标题一", "标题二"));
        String result = WorkflowTemplateRenderer.render("${input.titles}", input, Map.of(), 1);
        assertEquals("标题一、标题二", result);
    }

    @Test
    void shouldRenderMissingVariableAsEmpty() {
        String result = WorkflowTemplateRenderer.render("A${steps.none.value}B", Map.of(), Map.of(), 1);
        assertEquals("AB", result);
    }

    @Test
    void shouldRenderParamsRecursively() {
        Map<String, Object> params = new LinkedHashMap<>();
        params.put("count", "${input.imageCount}");
        params.put("fixed", 3);
        Map<String, Object> input = Map.of("imageCount", "4");
        Map<String, Object> rendered = WorkflowTemplateRenderer.renderParams(params, input, Map.of(), 1);
        assertEquals("4", rendered.get("count"));
        assertEquals(3, rendered.get("fixed"));
    }
}
