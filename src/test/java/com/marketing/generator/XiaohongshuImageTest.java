package com.marketing.generator;

import com.marketing.generator.engine.MarkdownComposer;
import com.marketing.generator.engine.XiaohongshuImageFlow;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class XiaohongshuImageTest {

    private final XiaohongshuImageFlow flow = new XiaohongshuImageFlow(null, null, null);

    @Test
    void testCleanPrompt() {
        assertEquals("a beautiful cover",
                flow.cleanPrompt("```prompt\na beautiful cover\n```"),
                "应去除代码块包裹");
        assertEquals("real prompt",
                flow.cleanPrompt("<think>Mattis xuan</think>\nreal prompt"),
                "应去除 think 标签");
    }

    @Test
    void testExtractImageUrls() {
        String json1 = "{\"data\":{\"images\":[{\"url\":\"http://a.com/1.jpg\"},{\"url\":\"http://a.com/2.jpg\"}]}}";
        List<String> urls1 = XiaohongshuImageFlow.extractImageUrls(json1);
        assertEquals(2, urls1.size(), "应提取 2 个 URL: " + urls1);

        String json2 = "{\"images\":[{\"image_url\":\"http://b.com/x.png\"}]}";
        List<String> urls2 = XiaohongshuImageFlow.extractImageUrls(json2);
        assertEquals(1, urls2.size(), "应提取 1 个 URL: " + urls2);
    }

    @Test
    void testMarkdownComposer() {
        String result = MarkdownComposer.compose("文案内容",
                Arrays.asList("http://a.com/1.jpg"));
        assertTrue(result.contains("![](http://a.com/1.jpg)"),
                "应含标准 Markdown 图片语法: " + result);
        int imgIdx = result.indexOf("![](http://a.com/1.jpg)");
        int txtIdx = result.indexOf("文案内容");
        assertTrue(imgIdx >= 0 && txtIdx > imgIdx,
                "图片应置于文案之前: " + result);
    }

    @Test
    void testMarkdownComposerCleanThink() {
        assertEquals("正文",
                MarkdownComposer.compose("<think>hidden</think>正文", Collections.emptyList()),
                "应去除 think 标签仅返回正文");
    }
}
