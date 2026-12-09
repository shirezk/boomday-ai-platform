package com.marketing.generator.engine;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 草稿生成规划器单元测试。采用纯 JUnit 5, 不启动 Spring 上下文,
 * 在 @BeforeEach 中手动调用 PlatformConfig.init() 完成平台配置初始化。
 */
class GenerationPlannerTest {

    private PlatformConfig platformConfig;
    private GenerationPlanner planner;

    @BeforeEach
    void setUp() {
        platformConfig = new PlatformConfig();
        platformConfig.init();
        planner = new GenerationPlanner(platformConfig);
    }

    @Test
    @DisplayName("text 类型计划: title -> body -> tags, 共 3 步")
    void testPlanTextContent() {
        GenerationPlan plan = planner.plan("为新款口红写一篇种草文案", List.of("rednote"), "text");

        assertEquals("text", plan.getContentType());
        assertEquals(3, plan.getSteps().size());
        assertEquals(GenerationStep.StepType.GENERATE_TITLE, plan.getSteps().get(0).getType());
        assertEquals(GenerationStep.StepType.GENERATE_BODY, plan.getSteps().get(1).getType());
        assertEquals(GenerationStep.StepType.GENERATE_TAGS, plan.getSteps().get(2).getType());
        assertEquals(List.of("rednote"), plan.getTargetPlatforms());
    }

    @Test
    @DisplayName("image 类型计划包含 generate-image 步骤")
    void testPlanImageContent() {
        GenerationPlan plan = planner.plan("生成海报与配图", List.of("rednote"), "image");

        assertEquals("image", plan.getContentType());
        boolean hasImageStep = plan.getSteps().stream()
                .anyMatch(s -> s.getType() == GenerationStep.StepType.GENERATE_IMAGE);
        assertTrue(hasImageStep, "image 类型计划应包含 GENERATE_IMAGE 步骤");
        assertEquals(4, plan.getSteps().size());
    }

    @Test
    @DisplayName("video 类型计划包含 generate-video 与 generate-script 步骤")
    void testPlanVideoContent() {
        GenerationPlan plan = planner.plan("请生成一条短视频内容", List.of("douyin"), "video");

        assertEquals("video", plan.getContentType());
        boolean hasVideoStep = plan.getSteps().stream()
                .anyMatch(s -> s.getType() == GenerationStep.StepType.GENERATE_VIDEO);
        boolean hasScriptStep = plan.getSteps().stream()
                .anyMatch(s -> s.getType() == GenerationStep.StepType.GENERATE_SCRIPT);
        assertTrue(hasVideoStep, "video 类型计划应包含 GENERATE_VIDEO 步骤");
        assertTrue(hasScriptStep, "video 类型计划应包含 GENERATE_SCRIPT 步骤");
        assertEquals(5, plan.getSteps().size());
    }

    @Test
    @DisplayName("步骤依赖关系正确: body 依赖 title, tags 依赖 title 与 body")
    void testDependencies() {
        GenerationPlan plan = planner.plan("促销文案", List.of("rednote"), "text");

        GenerationStep title = plan.getSteps().get(0);
        GenerationStep body = plan.getSteps().get(1);
        GenerationStep tags = plan.getSteps().get(2);

        assertTrue(title.getDependencies().isEmpty(), "title 应无依赖");
        assertEquals(List.of(0), body.getDependencies(), "body 应依赖 title(index=0)");
        assertTrue(tags.getDependencies().contains(0), "tags 应依赖 title(0)");
        assertTrue(tags.getDependencies().contains(1), "tags 应依赖 body(1)");
    }

    @Test
    @DisplayName("nextExecutableStep: 依赖完成后返回下一步, 全部完成返回 null")
    void testNextExecutableStep() {
        GenerationPlan plan = planner.plan("种草", List.of("rednote"), "text");

        // 初始: 仅 title 可执行
        GenerationStep first = plan.nextExecutableStep();
        assertNotNull(first);
        assertEquals(GenerationStep.StepType.GENERATE_TITLE, first.getType());

        // 完成 title 后, body 可执行
        first.setCompleted(true);
        GenerationStep second = plan.nextExecutableStep();
        assertNotNull(second);
        assertEquals(GenerationStep.StepType.GENERATE_BODY, second.getType());

        // body 未完成时, tags 不可执行
        GenerationStep shouldBeBody = plan.nextExecutableStep();
        assertEquals(GenerationStep.StepType.GENERATE_BODY, shouldBeBody.getType());

        // 完成 body, tags 可执行
        second.setCompleted(true);
        GenerationStep third = plan.nextExecutableStep();
        assertNotNull(third);
        assertEquals(GenerationStep.StepType.GENERATE_TAGS, third.getType());

        // 全部完成
        third.setCompleted(true);
        assertNull(plan.nextExecutableStep(), "全部完成后应返回 null");
        assertTrue(plan.isCompleted());
        assertEquals(100, plan.progressPercent());
    }

    @Test
    @DisplayName("平台配置: 小红书标题限 20 字, 抖音视频限 600 秒")
    void testPlatformConfig() {
        PlatformConfigItem rednote = platformConfig.getConfig("rednote");
        assertNotNull(rednote);
        assertEquals("小红书", rednote.getName());
        assertEquals(20, rednote.getMaxTitleLength(), "小红书标题应限 20 字");
        assertEquals(1000, rednote.getMaxBodyLength());
        assertEquals("3:4", rednote.getImageRatio());
        assertEquals(10, rednote.getTagsMax());

        PlatformConfigItem douyin = platformConfig.getConfig("douyin");
        assertNotNull(douyin);
        assertEquals("抖音", douyin.getName());
        assertEquals(600, douyin.getVideoMaxDuration(), "抖音视频应限 600 秒");
        assertEquals(55, douyin.getMaxTitleLength());

        // TikTok 验证
        PlatformConfigItem tiktok = platformConfig.getConfig("tiktok");
        assertNotNull(tiktok);
        assertEquals("TikTok", tiktok.getName());
        assertEquals(600, tiktok.getVideoMaxDuration());
        assertEquals("9:16", tiktok.getImageRatio());

        // 14 个平台
        assertEquals(14, platformConfig.listAllPlatforms().size(), "应配置 14 个平台");
    }

    @Test
    @DisplayName("内容校验: 超长标题被拒绝, 合法标题通过")
    void testValidateContent() {
        // 小红书标题限 20 字, 21 字应被拒绝
        String longTitle = "这是一条超过二十个字符的小红书标题用来测试超长拒绝逻辑呀";
        assertTrue(longTitle.length() > 20, "前置: 标题长度需大于 20");
        ValidationResult fail = platformConfig.validateContent("rednote", longTitle, null, null);
        assertFalse(fail.isPassed(), "超长标题应被拒绝");
        assertNotNull(fail.getReason());

        // 合法标题通过
        ValidationResult pass = platformConfig.validateContent("rednote", "短标题", "正文", List.of("标签1"));
        assertTrue(pass.isPassed(), "合法内容应通过校验");

        // 抖音标签超过 8 个被拒
        ValidationResult failTags = platformConfig.validateContent("douyin", "标题",
                "正文", Arrays.asList("a", "b", "c", "d", "e", "f", "g", "h", "i"));
        assertFalse(failTags.isPassed(), "抖音标签超 8 个应被拒绝");

        // 未知平台
        ValidationResult failPlatform = platformConfig.validateContent("unknown_platform", "标题", null, null);
        assertFalse(failPlatform.isPassed(), "未知平台应被拒绝");

        // 进度计算 - 空计划
        GenerationPlan emptyPlan = new GenerationPlan();
        assertEquals(0, emptyPlan.progressPercent());
        assertTrue(emptyPlan.isCompleted(), "空计划应视为已完成");
    }

    @Test
    @DisplayName("replan: 在现有 plan 基础上追加步骤")
    void testReplan() {
        GenerationPlan base = planner.plan("促销文案", List.of("rednote"), "text");
        int originalSize = base.getSteps().size();
        assertEquals(3, originalSize);

        GenerationPlan merged = planner.replan(base, "再来一张配图");
        assertEquals("image", resolveLastContentType(merged, originalSize));
        assertTrue(merged.getSteps().size() > originalSize, "replan 后步骤数应增加");
        assertEquals(2, merged.getRequirements().size(), "需求应包含原始与 replan 追加项");
    }

    @Test
    @DisplayName("自动识别 contentType: 关键词 image/video/mixed")
    void testAutoDetectContentType() {
        assertEquals("text", planner.plan("写一篇笔记", Collections.emptyList(), null).getContentType());
        assertEquals("image", planner.plan("生成配图和图片", Collections.emptyList(), null).getContentType());
        assertEquals("video", planner.plan("请帮我做一条 video", Collections.emptyList(), null).getContentType());
        assertEquals("mixed", planner.plan("需要图片和视频", Collections.emptyList(), null).getContentType());
    }

    private String resolveLastContentType(GenerationPlan plan, int fromIndex) {
        for (int i = fromIndex; i < plan.getSteps().size(); i++) {
            if (plan.getSteps().get(i).getType() == GenerationStep.StepType.GENERATE_IMAGE) {
                return "image";
            }
            if (plan.getSteps().get(i).getType() == GenerationStep.StepType.GENERATE_VIDEO) {
                return "video";
            }
        }
        return "text";
    }
}
