package com.marketing.generator.integration;

import com.marketing.generator.common.BusinessException;
import com.marketing.generator.config.HttpClientConfig;
import com.marketing.generator.service.ApiKeyService;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 视频 Provider 多 Key 容错：首个 Key 401 时自动切换，且后续查询复用提交成功的 Key。
 */
class VideoProviderKeyRotationTest {

    @Test
    void cogVideo_submitRotatesKeyAndQueryReusesIt() {
        HttpClientConfig config = httpClientConfig();
        ApiKeyService apiKeyService = mock(ApiKeyService.class);
        when(apiKeyService.getEnabledKeys("zhipu_video")).thenReturn(List.of("bad-key", "good-key"));
        CogVideoXClient client = spy(new CogVideoXClient(apiKeyService, config));

        doThrow(authError())
                .doReturn("{\"id\":\"cog-1\",\"task_status\":\"PROCESSING\"}")
                .when(client).doPost(anyString(), anyMap(), anyString(), anyInt(), anyInt());
        doReturn("{\"task_status\":\"PROCESSING\"}")
                .when(client).doGet(anyString(), anyMap(), anyInt(), anyInt());

        String resp = client.submitVideo("cogvideox-3", "一只猫", null, "5", "1080x1920", "speed", 30, false);
        assertTrue(resp.contains("cog-1"));
        verify(client, times(2)).doPost(anyString(), anyMap(), anyString(), anyInt(), anyInt());

        client.queryVideo("cog-1");
        ArgumentCaptor<Map<String, String>> headersCaptor = ArgumentCaptor.forClass(Map.class);
        verify(client).doGet(anyString(), headersCaptor.capture(), anyInt(), anyInt());
        assertEquals("Bearer good-key", headersCaptor.getValue().get("Authorization"));
    }

    @Test
    void cogVideo_submitRotatesKeyOnQuotaExhausted() {
        HttpClientConfig config = httpClientConfig();
        ApiKeyService apiKeyService = mock(ApiKeyService.class);
        when(apiKeyService.getEnabledKeys("zhipu_video")).thenReturn(List.of("empty-key", "paid-key"));
        CogVideoXClient client = spy(new CogVideoXClient(apiKeyService, config));

        doThrow(quotaError())
                .doReturn("{\"id\":\"cog-2\",\"task_status\":\"PROCESSING\"}")
                .when(client).doPost(anyString(), anyMap(), anyString(), anyInt(), anyInt());

        String resp = client.submitVideo("cogvideox-3", "一只猫", null, "5", "1080x1920", "speed", 30, false);

        assertTrue(resp.contains("cog-2"));
        verify(client, times(2)).doPost(anyString(), anyMap(), anyString(), anyInt(), anyInt());
    }

    @Test
    void minimax_imageRotatesKey() {
        HttpClientConfig config = httpClientConfig();
        ApiKeyService apiKeyService = mock(ApiKeyService.class);
        when(apiKeyService.getEnabledKeys(eq("minimax_image"))).thenReturn(List.of("bad-key", "good-key"));
        MinimaxMediaClient client = spy(new MinimaxMediaClient(apiKeyService, config));
        doThrow(authError())
                .doReturn("{\"data\":[{\"url\":\"https://cdn/a.png\"}],\"base_resp\":{\"status_code\":0}}")
                .when(client).doPost(anyString(), anyMap(), anyString(), anyInt(), anyInt());

        String resp = client.generateImage("一只猫");

        assertTrue(resp.contains("https://cdn/a.png"));
        ArgumentCaptor<String> bodyCaptor = ArgumentCaptor.forClass(String.class);
        verify(client, times(2)).doPost(anyString(), anyMap(), bodyCaptor.capture(), anyInt(), anyInt());
        assertTrue(bodyCaptor.getAllValues().get(1).contains("\"aigc_watermark\":false"));
    }

    private HttpClientConfig httpClientConfig() {
        HttpClientConfig config = new HttpClientConfig();
        config.setConnectTimeout(1000);
        config.setReadTimeout(1000);
        return config;
    }

    private BusinessException authError() {
        return new BusinessException(500, "第三方鉴权失败(HTTP 401): "
                + "{\"error\":{\"code\":\"1000\",\"message\":\"身份验证失败。\"}}");
    }

    /** 智谱 429 余额不足（code 1113），属于 Key 级失败。 */
    private BusinessException quotaError() {
        return new BusinessException(500, "第三方Key不可用(HTTP 429): {\"error\":{\"code\":\"1113\","
                + "\"message\":\"余额不足或无可用资源包,请充值。\"}}");
    }
}
