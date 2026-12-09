package com.marketing.generator.integration.asr;

import cn.hutool.json.JSONArray;
import cn.hutool.json.JSONObject;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MimoAsrStreamParserTest {

    @Test
    void incrementalChunksAreAppended() {
        MimoAsrStreamParser parser = new MimoAsrStreamParser();
        List<String> deltas = new ArrayList<>();

        parser.acceptLine(line(chunk("你好")), delta -> deltas.add(delta.text()));
        parser.acceptLine(line(chunk("，世界")), delta -> deltas.add(delta.text()));

        assertEquals(List.of("你好", "，世界"), deltas);
        assertEquals("你好，世界", parser.text());
        assertTrue(parser.hasEmitted());
    }

    @Test
    void cumulativeChunksAreDiffedWithoutDuplication() {
        MimoAsrStreamParser parser = new MimoAsrStreamParser();
        List<String> deltas = new ArrayList<>();

        parser.acceptLine(line(chunk("你好")), delta -> deltas.add(delta.text()));
        parser.acceptLine(line(chunk("你好世界")), delta -> deltas.add(delta.text()));
        parser.acceptLine(line(chunk("你好世界")), delta -> deltas.add(delta.text()));

        assertEquals(List.of("你好", "世界"), deltas);
        assertEquals("你好世界", parser.text());
    }

    @Test
    void arrayContentIsJoined() {
        MimoAsrStreamParser parser = new MimoAsrStreamParser();

        JSONArray content = new JSONArray();
        JSONObject part = new JSONObject();
        part.set("text", "今天天气");
        content.add(part);

        JSONObject delta = new JSONObject();
        delta.set("content", content);
        JSONObject choice = new JSONObject();
        choice.set("delta", delta);
        JSONArray choices = new JSONArray();
        choices.add(choice);
        JSONObject obj = new JSONObject();
        obj.set("choices", choices);

        parser.acceptLine(line(obj.toString()), d -> {
        });

        assertEquals("今天天气", parser.text());
    }

    @Test
    void doneAndHeartbeatAreIgnored() {
        MimoAsrStreamParser parser = new MimoAsrStreamParser();

        parser.acceptLine(": ping", delta -> {
        });
        parser.acceptLine("data: [DONE]", delta -> {
        });
        parser.acceptLine("data: ", delta -> {
        });

        assertTrue(parser.text().isEmpty());
    }

    @Test
    void errorObjectMapsToAsrException() {
        MimoAsrStreamParser parser = new MimoAsrStreamParser();
        JSONObject error = new JSONObject();
        error.set("message", "rate limit exceeded");
        JSONObject obj = new JSONObject();
        obj.set("error", error);

        AsrException ex = assertThrows(AsrException.class,
                () -> parser.acceptLine(line(obj.toString()), delta -> {
                }));

        assertEquals(AsrErrorCode.RATE_LIMITED, ex.errorCode());
    }

    @Test
    void syncResponseTextIsExtracted() {
        JSONObject message = new JSONObject();
        message.set("content", "同步识别结果");
        JSONObject choice = new JSONObject();
        choice.set("message", message);
        JSONArray choices = new JSONArray();
        choices.add(choice);
        JSONObject obj = new JSONObject();
        obj.set("choices", choices);

        assertEquals("同步识别结果", MimoAsrStreamParser.extractText(obj));
    }

    private String chunk(String text) {
        JSONObject delta = new JSONObject();
        delta.set("content", text);
        JSONObject choice = new JSONObject();
        choice.set("delta", delta);
        JSONArray choices = new JSONArray();
        choices.add(choice);
        JSONObject obj = new JSONObject();
        obj.set("choices", choices);
        return obj.toString();
    }

    private String line(String data) {
        return "data: " + data;
    }
}
