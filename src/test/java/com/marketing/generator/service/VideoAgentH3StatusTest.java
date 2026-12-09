package com.marketing.generator.service;

import com.marketing.generator.integration.CogVideoXClient;
import com.marketing.generator.integration.MinimaxMediaClient;
import com.marketing.generator.mapper.GenTaskResultMapper;
import com.marketing.generator.mapper.SysLlmModelMapper;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * MiniMax-H3 状态查询：按模型名路由到 V2 协议。
 */
class VideoAgentH3StatusTest {

    @Test
    void queryH3Status_succeededReturnsVideoUrl() {
        MinimaxMediaClient minimax = mock(MinimaxMediaClient.class);
        when(minimax.queryVideoV2("h3-1")).thenReturn(
                "{\"task\":{\"id\":\"h3-1\",\"status\":\"succeeded\",\"content\":{\"url\":\"https://cdn/h3.mp4\"}}}");
        VideoAgentService service = service(minimax);

        Map<String, Object> status = service.queryVideoStatus("minimax_video", "h3-1", "MiniMax-H3-Lite");

        assertEquals("success", status.get("status"));
        assertEquals("https://cdn/h3.mp4", status.get("videoUrl"));
    }

    @Test
    void queryH3Status_failedMarksFailed() {
        MinimaxMediaClient minimax = mock(MinimaxMediaClient.class);
        when(minimax.queryVideoV2("h3-2")).thenReturn(
                "{\"task\":{\"id\":\"h3-2\",\"status\":\"failed\"}}");
        VideoAgentService service = service(minimax);

        Map<String, Object> status = service.queryVideoStatus("minimax_video", "h3-2", "MiniMax-H3-Highspeed");

        assertEquals("failed", status.get("status"));
        assertNull(status.get("videoUrl"));
    }

    @Test
    void queryNonH3MinimaxModel_marksFailedWithoutCallingThirdParty() {
        MinimaxMediaClient minimax = mock(MinimaxMediaClient.class);
        VideoAgentService service = service(minimax);

        Map<String, Object> status = service.queryVideoStatus("minimax_video", "legacy-1", "MiniMax-Hailuo-2.3");

        assertEquals("failed", status.get("status"));
        assertTrue(String.valueOf(status.get("message")).contains("H3"));
        verify(minimax, never()).queryVideoV2("legacy-1");
    }

    private VideoAgentService service(MinimaxMediaClient minimax) {
        return new VideoAgentService(mock(SysLlmModelMapper.class),
                mock(LlmDispatchService.class),
                mock(ImageDispatchService.class),
                minimax,
                mock(CogVideoXClient.class),
                mock(GenTaskService.class),
                mock(FeaturePointsService.class),
                mock(GenTaskResultMapper.class));
    }
}
