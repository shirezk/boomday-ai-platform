package com.marketing.generator;

import com.marketing.generator.common.BusinessException;
import com.marketing.generator.config.HttpClientConfig;
import com.marketing.generator.integration.HotTopicClient;
import org.junit.jupiter.api.Test;

import java.net.InetSocketAddress;
import java.net.Socket;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

class ClientTest {

    private final HotTopicClient hotTopicClient = new HotTopicClient(null, new HttpClientConfig());

    @Test
    void testHotTopicClient() {
        assumeTrue(networkReachable(), "网络不可用，跳过热点接口测试");
        String result;
        try {
            result = hotTopicClient.fetchHot("weibo");
        } catch (BusinessException e) {
            // 第三方热点接口限流/不可用时跳过，避免外部依赖导致构建不稳定
            assumeTrue(false, "热点接口暂时不可用，跳过: " + e.getMessage());
            return;
        }
        assertNotNull(result);
        assertFalse(result.isBlank(), "热点返回不应为空");
        assertTrue(result.contains("data"), "热点响应应包含 data 字段: " + result);
    }

    private boolean networkReachable() {
        try (Socket socket = new Socket()) {
            socket.connect(new InetSocketAddress("60s.viki.moe", 443), 3000);
            return true;
        } catch (Exception e) {
            return false;
        }
    }
}
