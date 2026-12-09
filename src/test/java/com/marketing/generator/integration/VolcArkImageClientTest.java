package com.marketing.generator.integration;

import com.marketing.generator.common.BusinessException;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 火山方舟 Seedream 图片客户端：尺寸映射与响应解析。
 */
class VolcArkImageClientTest {

    private final VolcArkImageClient client = new VolcArkImageClient(null, null);

    @Test
    void mapSize_uses1_5KWithinPricingTier() {
        assertEquals("2048x1152", VolcArkImageClient.mapSize("16:9"));
        assertEquals("1152x2048", VolcArkImageClient.mapSize("9:16"));
        assertEquals("1792x1344", VolcArkImageClient.mapSize("4:3"));
        assertEquals("1344x1792", VolcArkImageClient.mapSize("3:4"));
        assertEquals("1536x1536", VolcArkImageClient.mapSize("1:1"));
        assertEquals("2352x1008", VolcArkImageClient.mapSize("21:9"));
        // 未知/空画幅回退到正方形
        assertEquals("1536x1536", VolcArkImageClient.mapSize(null));
        assertEquals("1536x1536", VolcArkImageClient.mapSize("5:7"));
    }

    @Test
    void extractFirstImage_prefersUrl() {
        String resp = "{\"data\":[{\"url\":\"https://cdn/a.png\",\"size\":\"2048x1152\"}]}";
        assertEquals("https://cdn/a.png", client.extractFirstImage(resp));
    }

    @Test
    void extractFirstImage_supportsBase64() {
        String resp = "{\"data\":[{\"b64_json\":\"QUJD\"}]}";
        assertEquals("data:image/png;base64,QUJD", client.extractFirstImage(resp));
        assertTrue(client.extractFirstImage(resp).startsWith("data:image/"));
    }

    @Test
    void validateResponse_throwsReadableErrorForArkBizError() {
        String resp = "{\"error\":{\"code\":\"ModelNotOpen\",\"message\":\"The model has not been activated\"}}";
        BusinessException e = assertThrows(BusinessException.class, () -> client.validateResponse(resp));
        assertTrue(e.getMessage().contains("ModelNotOpen"));
        assertTrue(e.getMessage().contains("not been activated"));
    }

    @Test
    void validateResponse_rejectsEmptyAndMalformedBody() {
        assertThrows(BusinessException.class, () -> client.validateResponse(""));
        assertThrows(BusinessException.class, () -> client.validateResponse("not-a-json"));
    }
}
