package com.marketing.generator.integration;

import com.marketing.generator.common.BusinessException;
import com.marketing.generator.config.HttpClientConfig;
import com.marketing.generator.service.ApiKeyService;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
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
 * 智谱图片通道：尺寸映射、响应解析与多 Key 鉴权失败自动切换（不发起真实网络请求）。
 */
class ZhipuImageClientTest {

    private final ZhipuImageClient client = new ZhipuImageClient(null, null);

    @Test
    void mapSize_forCommonAspectRatios() {
        assertEquals("768x1344", ZhipuImageClient.mapSize("9:16"));
        assertEquals("1344x768", ZhipuImageClient.mapSize("16:9"));
        assertEquals("1024x1024", ZhipuImageClient.mapSize("1:1"));
        assertEquals("1024x1024", ZhipuImageClient.mapSize(null));
    }

    @Test
    void extractFirstImage_fromUrl() {
        String resp = "{\"data\":[{\"url\":\"https://cdn/glm.png\"}]}";
        assertEquals("https://cdn/glm.png", client.extractFirstImage(resp));
    }

    @Test
    void extractFirstImage_fromBase64() {
        String resp = "{\"data\":[{\"b64_json\":\"QUJD\"}]}";
        assertTrue(client.extractFirstImage(resp).startsWith("data:image/png;base64,"));
    }

    @Test
    void extractFirstImage_whenError_throws() {
        String resp = "{\"error\":{\"message\":\"额度不足\"}}";
        BusinessException e = assertThrows(BusinessException.class, () -> client.extractFirstImage(resp));
        assertTrue(e.getMessage().contains("额度不足"));
    }

    @Test
    void generateImage_disablesAigcWatermark() {
        ZhipuImageClient spyClient = spyClient(List.of("good-key"));
        doReturn("{\"data\":[{\"url\":\"https://cdn/ok.png\"}]}")
                .when(spyClient).doPost(anyString(), anyMap(), anyString(), anyInt(), anyInt());

        spyClient.generateImage("glm-image", "测试提示词", "9:16");

        ArgumentCaptor<String> bodyCaptor = ArgumentCaptor.forClass(String.class);
        verify(spyClient).doPost(anyString(), anyMap(), bodyCaptor.capture(), anyInt(), anyInt());
        assertTrue(bodyCaptor.getValue().contains("\"watermark_enabled\":false"));
    }

    @Test
    void generateImage_whenFirstKeyUnauthorized_switchesToNextKey() {
        ZhipuImageClient spyClient = spyClient(List.of("bad-key", "good-key"));
        doThrow(authError())
                .doReturn("{\"data\":[{\"url\":\"https://cdn/ok.png\"}]}")
                .when(spyClient).doPost(anyString(), anyMap(), anyString(), anyInt(), anyInt());

        String resp = spyClient.generateImage("glm-image", "测试提示词", "9:16");

        assertTrue(resp.contains("https://cdn/ok.png"));
        verify(spyClient, times(2)).doPost(anyString(), anyMap(), anyString(), anyInt(), anyInt());
    }

    @Test
    void generateImage_whenAllKeysUnauthorized_throwsFriendlyAuthError() {
        ZhipuImageClient spyClient = spyClient(List.of("bad-key-1", "bad-key-2"));
        doThrow(authError()).when(spyClient)
                .doPost(anyString(), anyMap(), anyString(), anyInt(), anyInt());

        BusinessException e = assertThrows(BusinessException.class,
                () -> spyClient.generateImage("glm-image", "测试提示词", "9:16"));

        assertTrue(e.getMessage().contains("鉴权失败"));
        assertTrue(e.getMessage().contains("zhipu_video"));
        verify(spyClient, times(2)).doPost(anyString(), anyMap(), anyString(), anyInt(), anyInt());
    }

    @Test
    void generateImage_whenFirstKeyQuotaExhausted_switchesToNextKey() {
        ZhipuImageClient spyClient = spyClient(List.of("empty-key", "paid-key"));
        doThrow(quotaError())
                .doReturn("{\"data\":[{\"url\":\"https://cdn/paid.png\"}]}")
                .when(spyClient).doPost(anyString(), anyMap(), anyString(), anyInt(), anyInt());

        String resp = spyClient.generateImage("glm-image", "测试提示词", "9:16");

        assertTrue(resp.contains("https://cdn/paid.png"));
        verify(spyClient, times(2)).doPost(anyString(), anyMap(), anyString(), anyInt(), anyInt());
    }

    @Test
    void generateImage_whenRateLimited_switchesToNextKey() {
        ZhipuImageClient spyClient = spyClient(List.of("limited-key", "good-key"));
        doThrow(new BusinessException(500, "第三方Key不可用(HTTP 429): {\"error\":{\"code\":\"1302\","
                + "\"message\":\"并发请求过多，请稍后重试\"}}"))
                .doReturn("{\"data\":[{\"url\":\"https://cdn/ok.png\"}]}")
                .when(spyClient).doPost(anyString(), anyMap(), anyString(), anyInt(), anyInt());

        String resp = spyClient.generateImage("glm-image", "测试提示词", "9:16");

        assertTrue(resp.contains("https://cdn/ok.png"));
        verify(spyClient, times(2)).doPost(anyString(), anyMap(), anyString(), anyInt(), anyInt());
    }

    @Test
    void generateImage_whenAllKeysQuotaExhausted_reportsLastError() {
        ZhipuImageClient spyClient = spyClient(List.of("empty-key-1", "empty-key-2"));
        doThrow(quotaError()).when(spyClient)
                .doPost(anyString(), anyMap(), anyString(), anyInt(), anyInt());

        BusinessException e = assertThrows(BusinessException.class,
                () -> spyClient.generateImage("glm-image", "测试提示词", "9:16"));

        assertTrue(e.getMessage().contains("均不可用"));
        assertTrue(e.getMessage().contains("最后错误"));
        assertTrue(e.getMessage().contains("余额不足"));
        verify(spyClient, times(2)).doPost(anyString(), anyMap(), anyString(), anyInt(), anyInt());
    }

    private ZhipuImageClient spyClient(List<String> keys) {
        ApiKeyService apiKeyService = mock(ApiKeyService.class);
        when(apiKeyService.getEnabledKeys(eq("zhipu_video"))).thenReturn(keys);
        HttpClientConfig config = new HttpClientConfig();
        config.setConnectTimeout(1000);
        config.setReadTimeout(1000);
        return spy(new ZhipuImageClient(apiKeyService, config));
    }

    private BusinessException authError() {
        return new BusinessException(500, "第三方调用失败: https://open.bigmodel.cn/api/paas/v4/images/generations"
                + " HTTP 401: {\"error\":{\"code\":\"1000\",\"message\":\"身份验证失败。\"}}");
    }

    /** 与 AbstractApiClient 对 429 的封装一致：余额不足时返回 code 1113。 */
    private BusinessException quotaError() {
        return new BusinessException(500, "第三方Key不可用(HTTP 429): {\"error\":{\"code\":\"1113\","
                + "\"message\":\"余额不足或无可用资源包,请充值。\"}}");
    }
}
