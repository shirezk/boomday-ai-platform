package com.marketing.generator;

import com.marketing.generator.engine.GenerateContext;
import com.marketing.generator.engine.PromptComposer;
import com.marketing.generator.service.PromptTemplateService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class PromptRenderTest {

    @Mock
    private PromptTemplateService promptTemplateService;

    private PromptComposer composer;

    @BeforeEach
    void setUp() {
        composer = new PromptComposer(promptTemplateService);
    }

    @Test
    void render_includesFallbackSkillAndBrandContext() {
        when(promptTemplateService.getFallbackByPlatform(eq("xiaohongshu"), any(), any()))
                .thenReturn("基础系统指令");
        when(promptTemplateService.getSkillByPlatform(eq("xiaohongshu"), any(), any()))
                .thenReturn("Skill 指令");

        GenerateContext ctx = context();
        ctx.setBrandContext("【品牌档案】\n品牌名：Acme");

        String[] result = composer.compose(ctx);

        assertTrue(result[0].startsWith("基础系统指令\n\nSkill 指令"));
        assertFalse(result[0].contains("品牌档案"));
        assertEquals(result[0], ctx.getFullSystemPrompt());
        assertTrue(result[1].contains("品牌档案：\n【品牌档案】\n品牌名：Acme"));
        assertTrue(result[1].contains("品牌/产品：Acme"));
        assertTrue(result[1].contains("用户指定热点：露营"));
    }

    @Test
    void render_blankBrandContextIsOmitted() {
        when(promptTemplateService.getFallbackByPlatform(eq("xiaohongshu"), any(), any()))
                .thenReturn("基础系统指令");
        when(promptTemplateService.getSkillByPlatform(eq("xiaohongshu"), any(), any()))
                .thenReturn("Skill 指令");

        GenerateContext ctx = context();
        ctx.setBrandContext("   ");

        String[] result = composer.compose(ctx);

        assertTrue(result[0].startsWith("基础系统指令\n\nSkill 指令"));
        assertFalse(result[0].contains("品牌档案"));
    }

    @Test
    void render_channelUsesChannelSpecificTemplates() {
        when(promptTemplateService.getFallbackByPlatformAndChannel(eq("douyin"), eq("video"), any(), any()))
                .thenReturn("视频基础指令");
        when(promptTemplateService.getSkillByPlatformAndChannel(eq("douyin"), eq("video"), any(), any()))
                .thenReturn("视频 Skill");

        GenerateContext ctx = context();
        ctx.setPlatform("douyin");
        ctx.setChannel("video");

        String[] result = composer.compose(ctx);

        assertTrue(result[0].startsWith("视频基础指令\n\n视频 Skill"));
    }

    @Test
    void render_appendsUserPrompt() {
        when(promptTemplateService.getFallbackByPlatform(eq("xiaohongshu"), any(), any()))
                .thenReturn("基础系统指令");
        when(promptTemplateService.getSkillByPlatform(eq("xiaohongshu"), any(), any()))
                .thenReturn("Skill 指令");

        GenerateContext ctx = context();
        ctx.setUserPrompt("语气更活泼");

        String[] result = composer.compose(ctx);

        assertTrue(result[1].endsWith("【用户补充指令】\n语气更活泼"));
        assertEquals(result[1], ctx.getFullUserPrompt());
    }

    private GenerateContext context() {
        GenerateContext ctx = new GenerateContext();
        ctx.setBrand("Acme");
        ctx.setPlatform("xiaohongshu");
        ctx.setHotTopic("露营");
        ctx.setUserId(10L);
        ctx.setTaskId(7L);
        return ctx;
    }
}
