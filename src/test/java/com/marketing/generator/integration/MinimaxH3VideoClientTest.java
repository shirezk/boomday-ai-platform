package com.marketing.generator.integration;

import cn.hutool.json.JSONArray;
import cn.hutool.json.JSONObject;
import cn.hutool.json.JSONUtil;
import com.marketing.generator.common.BusinessException;
import com.marketing.generator.config.HttpClientConfig;
import com.marketing.generator.service.ApiKeyService;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * MiniMax-H3 视频生成 V2 接口：请求体构造、参数归一、错误解析与多域名/多 Key 容错。
 */
class MinimaxH3VideoClientTest {

    @Test
    void submitTextToVideo_buildsContentArrayAndClampsDuration() {
        ApiKeyService apiKeyService = mock(ApiKeyService.class);
        when(apiKeyService.getEnabledKeys("minimax_video")).thenReturn(List.of("key-1"));
        MinimaxMediaClient client = spy(new MinimaxMediaClient(apiKeyService, httpClientConfig()));
        doReturn(new AbstractApiClient.ApiResponse(200, "{\"task_id\":\"h3-1\"}"))
                .when(client).exchange(anyBoolean(), anyString(), anyMap(), any(), anyInt(), anyInt());

        String resp = client.submitVideoV2("MiniMax-H3", "一只猫在花园里散步", 20, "9:16", "768P", null);

        assertTrue(resp.contains("h3-1"));
        ArgumentCaptor<String> urlCaptor = ArgumentCaptor.forClass(String.class);
        ArgumentCaptor<String> bodyCaptor = ArgumentCaptor.forClass(String.class);
        verify(client).exchange(anyBoolean(), urlCaptor.capture(), anyMap(), bodyCaptor.capture(), anyInt(), anyInt());

        assertTrue(urlCaptor.getValue().endsWith("/v2/video_generation"));
        JSONObject body = JSONUtil.parseObj(bodyCaptor.getValue());
        assertEquals("MiniMax-H3", body.getStr("model"));
        assertEquals(15, body.getInt("duration"));
        assertEquals("768P", body.getStr("resolution"));
        assertEquals("9:16", body.getStr("ratio"));
        assertFalse(body.getBool("aigc_watermark"));
        JSONArray content = body.getJSONArray("content");
        assertEquals(1, content.size());
        assertEquals("text", content.getJSONObject(0).getStr("type"));
        assertEquals("一只猫在花园里散步", content.getJSONObject(0).getStr("text"));
    }

    @Test
    void submitImageToVideo_liteDowngrades2KAndOmitsRatio() {
        ApiKeyService apiKeyService = mock(ApiKeyService.class);
        when(apiKeyService.getEnabledKeys("minimax_video")).thenReturn(List.of("key-1"));
        MinimaxMediaClient client = spy(new MinimaxMediaClient(apiKeyService, httpClientConfig()));
        doReturn(new AbstractApiClient.ApiResponse(200, "{\"task_id\":\"h3-2\"}"))
                .when(client).exchange(anyBoolean(), anyString(), anyMap(), any(), anyInt(), anyInt());

        client.submitVideoV2("MiniMax-H3-Lite", "镜头推进", 2, "9:16", "2K", "https://cdn/first.png");

        ArgumentCaptor<String> bodyCaptor = ArgumentCaptor.forClass(String.class);
        verify(client).exchange(anyBoolean(), anyString(), anyMap(), bodyCaptor.capture(), anyInt(), anyInt());
        JSONObject body = JSONUtil.parseObj(bodyCaptor.getValue());
        // Lite 不支持 2K，降级到 768P；时长下限 4 秒
        assertEquals("768P", body.getStr("resolution"));
        assertEquals(4, body.getInt("duration"));
        // 图生视频比例由首帧决定，不传 ratio
        assertNull(body.getStr("ratio"));
        JSONArray content = body.getJSONArray("content");
        assertEquals(2, content.size());
        JSONObject image = content.getJSONObject(1);
        assertEquals("image_url", image.getStr("type"));
        assertEquals("first_frame", image.getStr("role"));
        assertEquals("https://cdn/first.png", image.getJSONObject("image_url").getStr("url"));
    }

    @Test
    void submitBaseH3_keeps2KResolution() {
        ApiKeyService apiKeyService = mock(ApiKeyService.class);
        when(apiKeyService.getEnabledKeys("minimax_video")).thenReturn(List.of("key-1"));
        MinimaxMediaClient client = spy(new MinimaxMediaClient(apiKeyService, httpClientConfig()));
        doReturn(new AbstractApiClient.ApiResponse(200, "{\"task_id\":\"h3-2k\"}"))
                .when(client).exchange(anyBoolean(), anyString(), anyMap(), any(), anyInt(), anyInt());

        client.submitVideoV2("MiniMax-H3", "航拍城市夜景", 8, "16:9", "2048x1080", null);

        ArgumentCaptor<String> bodyCaptor = ArgumentCaptor.forClass(String.class);
        verify(client).exchange(anyBoolean(), anyString(), anyMap(), bodyCaptor.capture(), anyInt(), anyInt());
        JSONObject body = JSONUtil.parseObj(bodyCaptor.getValue());
        assertEquals("2K", body.getStr("resolution"));
    }

    @Test
    void submit_rotatesKeyOnAuthFailure() {
        ApiKeyService apiKeyService = mock(ApiKeyService.class);
        when(apiKeyService.getEnabledKeys("minimax_video")).thenReturn(List.of("bad-key", "good-key"));
        MinimaxMediaClient client = spy(new MinimaxMediaClient(apiKeyService, httpClientConfig()));
        doReturn(new AbstractApiClient.ApiResponse(401,
                "{\"type\":\"error\",\"error\":{\"type\":\"authorized_error\",\"message\":\"login fail (1004)\"}}"))
                .doReturn(new AbstractApiClient.ApiResponse(200, "{\"task_id\":\"h3-3\"}"))
                .when(client).exchange(anyBoolean(), anyString(), anyMap(), any(), anyInt(), anyInt());

        client.submitVideoV2("MiniMax-H3", "测试", 6, "16:9", "768P", null);

        ArgumentCaptor<Map<String, String>> headerCaptor = ArgumentCaptor.forClass(Map.class);
        verify(client, times(2)).exchange(anyBoolean(), anyString(), headerCaptor.capture(), any(), anyInt(), anyInt());
        assertEquals("Bearer bad-key", headerCaptor.getAllValues().get(0).get("Authorization"));
        assertEquals("Bearer good-key", headerCaptor.getAllValues().get(1).get("Authorization"));
    }

    @Test
    void submit_fallsBackToChinaDomainWhenInternationalAuthFails() {
        ApiKeyService apiKeyService = mock(ApiKeyService.class);
        when(apiKeyService.getEnabledKeys("minimax_video")).thenReturn(List.of("cn-key"));
        MinimaxMediaClient client = spy(new MinimaxMediaClient(apiKeyService, httpClientConfig()));
        doReturn(new AbstractApiClient.ApiResponse(401,
                "{\"type\":\"error\",\"error\":{\"type\":\"authorized_error\",\"message\":\"login fail (1004)\"}}"))
                .doReturn(new AbstractApiClient.ApiResponse(200, "{\"task_id\":\"h3-4\"}"))
                .when(client).exchange(anyBoolean(), anyString(), anyMap(), any(), anyInt(), anyInt());

        client.submitVideoV2("MiniMax-H3", "测试", 6, "16:9", "768P", null);

        ArgumentCaptor<String> urlCaptor = ArgumentCaptor.forClass(String.class);
        verify(client, times(2)).exchange(anyBoolean(), urlCaptor.capture(), anyMap(), any(), anyInt(), anyInt());
        assertTrue(urlCaptor.getAllValues().get(0).startsWith("https://api.minimaxi.com"));
        assertTrue(urlCaptor.getAllValues().get(1).startsWith("https://api.minimax.cn"));
    }

    @Test
    void submit_surfacesThirdPartyErrorMessage() {
        ApiKeyService apiKeyService = mock(ApiKeyService.class);
        when(apiKeyService.getEnabledKeys("minimax_video")).thenReturn(List.of("key-1"));
        MinimaxMediaClient client = spy(new MinimaxMediaClient(apiKeyService, httpClientConfig()));
        doReturn(new AbstractApiClient.ApiResponse(400,
                "{\"type\":\"error\",\"error\":{\"type\":\"bad_request_error\",\"message\":\"invalid params (2013)\"}}"))
                .when(client).exchange(anyBoolean(), anyString(), anyMap(), any(), anyInt(), anyInt());

        BusinessException e = assertThrows(BusinessException.class,
                () -> client.submitVideoV2("MiniMax-H3", "测试", 6, "16:9", "768P", null));
        assertTrue(e.getMessage().contains("invalid params (2013)"));
    }

    @Test
    void queryVideoV2_returnsTaskBody() {
        ApiKeyService apiKeyService = mock(ApiKeyService.class);
        when(apiKeyService.getEnabledKeys("minimax_video")).thenReturn(List.of("key-1"));
        MinimaxMediaClient client = spy(new MinimaxMediaClient(apiKeyService, httpClientConfig()));
        String taskJson = "{\"task\":{\"id\":\"h3-5\",\"status\":\"succeeded\",\"content\":{\"url\":\"https://cdn/h3.mp4\"}}}";
        doReturn(new AbstractApiClient.ApiResponse(200, taskJson))
                .when(client).exchange(anyBoolean(), anyString(), anyMap(), any(), anyInt(), anyInt());

        String resp = client.queryVideoV2("h3-5");

        assertEquals(taskJson, resp);
        ArgumentCaptor<String> urlCaptor = ArgumentCaptor.forClass(String.class);
        verify(client).exchange(anyBoolean(), urlCaptor.capture(), anyMap(), any(), anyInt(), anyInt());
        assertEquals("https://api.minimaxi.com/v2/query/video_generation/h3-5", urlCaptor.getValue());
    }

    private HttpClientConfig httpClientConfig() {
        HttpClientConfig config = new HttpClientConfig();
        config.setConnectTimeout(1000);
        config.setReadTimeout(1000);
        return config;
    }
}
