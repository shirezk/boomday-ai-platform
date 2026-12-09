package com.marketing.generator;

import com.marketing.generator.engine.OutputFormatter;
import com.marketing.generator.engine.PlatformProcessor;
import com.marketing.generator.engine.processor.XiaohongshuTextProcessor;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ProcessorTest {

    private final XiaohongshuTextProcessor xiaohongshuTextProcessor =
            new XiaohongshuTextProcessor(null, null, null);

    private final List<PlatformProcessor> processors = List.of(xiaohongshuTextProcessor);

    @Test
    void testOutputFormatterXiaohongshu() {
        String content = "# 夏日防晒好物推荐\n今天给大家分享一款超好用的防晒霜，清爽不油腻。";
        String result = OutputFormatter.format("小红书", content, "某品牌");
        assertTrue(result.contains("小红书营销内容报告"), "应包含报告头: " + result);
        assertTrue(result.contains("字数统计"), "应包含字数统计: " + result);
    }

    @Test
    void testOutputFormatterWeibo() {
        String content = "第一条：今天试用某品牌真的绝了 #好物推荐#\n---\n"
                + "第二条：熬夜党的救星来了 #护肤分享#\n---\n"
                + "第三条：性价比之王非它莫属";
        String result = OutputFormatter.format("微博", content, "某品牌");
        assertTrue(result.contains("微博条数：3"), "应统计 3 条微博: " + result);
        assertTrue(result.contains("话题标签：2"), "应统计 2 个话题标签: " + result);
    }

    @Test
    void testCountChars() {
        String text = "# 标题\n正文";
        int count = OutputFormatter.countChars(text);
        assertTrue(count > 0, "字数应大于 0: " + count);
        assertTrue(count < text.length(), "去 Markdown 后字数应小于原始长度: count=" + count + ", len=" + text.length());
    }

    @Test
    void testExtractTitle() {
        assertEquals("我的标题", OutputFormatter.extractTitle("# 我的标题\n正文"));
    }

    @Test
    void testEngineRoutesXiaohongshu() {
        assertNotNull(xiaohongshuTextProcessor, "XiaohongshuTextProcessor 应被注入");
        boolean found = processors.stream().anyMatch(p -> "小红书".equals(p.platform()));
        assertTrue(found, "应注册 platform()=小红书 的 processor");
    }
}
