package com.marketing.generator.workflow;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class WorkflowTemplatesTest {

    @Test
    void shouldProvideFiveTemplates() {
        WorkflowTemplateRegistry registry = new WorkflowTemplateRegistry();
        assertEquals(5, registry.list().size());
        assertNotNull(registry.get("xhs_note_pack"));
        assertNotNull(registry.get("douyin_product_video"));
        assertNotNull(registry.get("wechat_article_pack"));
        assertNotNull(registry.get("ecommerce_launch_pack"));
        assertNotNull(registry.get("brand_weekly_pack"));
    }

    @Test
    void xhsShouldContainExpectedSteps() {
        WorkflowDefinition definition = WorkflowTemplates.xhsNotePack();
        List<String> keys = definition.getSteps().stream()
                .map(WorkflowDefinition.StepDef::getKey)
                .collect(Collectors.toList());
        assertTrue(keys.containsAll(List.of("angle", "copy", "cover", "images", "audio", "audit", "publish")));
        assertTrue(definition.getInputSchema().stream()
                .anyMatch(field -> "topic".equals(field.getKey()) && field.isRequired()));
    }

    @Test
    void douyinShouldContainVideoPipeline() {
        WorkflowDefinition definition = WorkflowTemplates.douyinProductVideo();
        List<String> types = definition.getSteps().stream()
                .map(WorkflowDefinition.StepDef::getType)
                .collect(Collectors.toList());
        assertTrue(types.containsAll(List.of("VIDEO_SCRIPT", "IMAGE_GENERATE", "VIDEO_GENERATE", "TTS", "COMPOSE")));
    }

    @Test
    void wechatShouldContainLayoutStep() {
        WorkflowDefinition definition = WorkflowTemplates.wechatArticlePack();
        assertTrue(definition.getSteps().stream()
                .anyMatch(step -> "layout".equals(step.getKey()) && step.isOptional()));
    }
}
