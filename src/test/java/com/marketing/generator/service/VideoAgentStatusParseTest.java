package com.marketing.generator.service;

import cn.hutool.json.JSONObject;
import cn.hutool.json.JSONUtil;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

/**
 * 第三方视频状态解析单元测试：覆盖 CogVideoX 的数组/对象两种返回结构。
 */
class VideoAgentStatusParseTest {

    @Test
    void extractCogVideoUrl_fromArrayResult() {
        JSONObject obj = JSONUtil.parseObj("{\"task_status\":\"SUCCESS\",\"video_result\":[{\"url\":\"https://cdn/video.mp4\",\"cover_image_url\":\"https://cdn/cover.jpg\"}]}");
        assertEquals("https://cdn/video.mp4", VideoAgentService.extractCogVideoUrl(obj));
        assertEquals("https://cdn/cover.jpg", VideoAgentService.extractCogCoverUrl(obj));
    }

    @Test
    void extractCogVideoUrl_fromObjectResult() {
        JSONObject obj = JSONUtil.parseObj("{\"video_result\":{\"url\":\"https://cdn/single.mp4\"}}");
        assertEquals("https://cdn/single.mp4", VideoAgentService.extractCogVideoUrl(obj));
        assertNull(VideoAgentService.extractCogCoverUrl(obj));
    }

    @Test
    void extractCogVideoUrl_fromDirectUrl() {
        JSONObject obj = JSONUtil.parseObj("{\"video_url\":\"https://cdn/direct.mp4\"}");
        assertEquals("https://cdn/direct.mp4", VideoAgentService.extractCogVideoUrl(obj));
    }

    @Test
    void extractCogVideoUrl_whenEmpty_returnsNull() {
        JSONObject obj = JSONUtil.parseObj("{\"task_status\":\"PROCESSING\"}");
        assertNull(VideoAgentService.extractCogVideoUrl(obj));
    }
}
