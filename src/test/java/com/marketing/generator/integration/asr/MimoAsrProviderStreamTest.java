package com.marketing.generator.integration.asr;

import com.marketing.generator.config.AsrProperties;
import com.marketing.generator.service.ApiKeyService;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * 用本地 HTTP Server 模拟 MiMo SSE，验证适配器请求构造与流式解析，
 * 不依赖真实 API Key 与公网。
 */
class MimoAsrProviderStreamTest {

    @TempDir
    Path tempDir;

    @Test
    void streamsTextFromSse() throws Exception {
        AtomicReference<String> requestBody = new AtomicReference<>();
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/v1/chat/completions", exchange -> {
            requestBody.set(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
            String sse = "data: {\"choices\":[{\"delta\":{\"content\":\"你好\"}}]}\n\n"
                    + "data: {\"choices\":[{\"delta\":{\"content\":\"，世界\"}}]}\n\n"
                    + "data: [DONE]\n\n";
            byte[] bytes = sse.getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", "text/event-stream");
            exchange.sendResponseHeaders(200, bytes.length);
            try (OutputStream output = exchange.getResponseBody()) {
                output.write(bytes);
            }
        });
        server.start();
        try {
            ApiKeyService apiKeyService = mock(ApiKeyService.class);
            when(apiKeyService.getEnabledKeys("xiaomi_mimo")).thenReturn(List.of("test-key"));

            AsrProperties properties = new AsrProperties();
            properties.setBaseUrl("http://127.0.0.1:" + server.getAddress().getPort()
                    + "/v1/chat/completions");
            MimoAsrProvider provider = new MimoAsrProvider(apiKeyService, properties);

            Path wav = tempDir.resolve("utterance.wav");
            byte[] audio = new byte[1024];
            audio[0] = 'R';
            audio[1] = 'I';
            audio[2] = 'F';
            audio[3] = 'F';
            audio[8] = 'W';
            audio[9] = 'A';
            audio[10] = 'V';
            audio[11] = 'E';
            Files.write(wav, audio);

            List<String> deltas = new ArrayList<>();
            provider.streamRecognize(new AsrRequest(wav, "audio/wav", "zh", 1000L, 1L, 2L, null),
                    delta -> deltas.add(delta.text()));

            assertEquals(List.of("你好", "，世界"), deltas);
            assertTrue(requestBody.get().contains("\"stream\":true"));
            assertTrue(requestBody.get().contains("mimo-v2.5-asr"));
            assertTrue(requestBody.get().contains("data:audio/wav;base64,"));
        } finally {
            server.stop(0);
        }
    }
}
