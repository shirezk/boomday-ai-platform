package com.marketing.generator;

import com.marketing.generator.dto.DouyinScript;
import com.marketing.generator.engine.VideoScriptParser;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class VideoScriptParserTest {

    @Test
    void testParseCleanThink() {
        String raw = "<think>思考</think>{\"title\":\"标题\",\"script_content\":\"内容\",\"video_prompt_en\":\"prompt\",\"tags\":[\"tag1\",\"tag2\"]}";
        DouyinScript script = VideoScriptParser.parse(raw);
        assertNotNull(script);
        assertEquals("标题", script.getTitle());
        assertEquals("内容", script.getScriptContent());
        assertEquals("prompt", script.getVideoPrompt());
        assertEquals(List.of("tag1", "tag2"), script.getTags());
    }

    @Test
    void testParseCodeBlock() {
        String raw = "```json\n{\"title\":\"x\",\"script_content\":\"y\",\"video_prompt_en\":\"p\"}\n```";
        DouyinScript script = VideoScriptParser.parse(raw);
        assertNotNull(script);
        assertEquals("x", script.getTitle());
        assertEquals("y", script.getScriptContent());
        assertEquals("p", script.getVideoPrompt());
        assertNotNull(script.getTags());
        assertTrue(script.getTags().isEmpty());
    }

    @Test
    void testParseTagsString() {
        String raw = "{\"title\":\"t\",\"tags\":\"a,b,c\"}";
        DouyinScript script = VideoScriptParser.parse(raw);
        assertNotNull(script);
        assertEquals("t", script.getTitle());
        assertEquals(List.of("a", "b", "c"), script.getTags());
    }

    @Test
    void testParseInvalid() {
        assertThrows(RuntimeException.class, () -> VideoScriptParser.parse("not json"));
    }
}
