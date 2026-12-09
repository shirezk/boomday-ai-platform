package com.marketing.generator.integration.aitoearn;

import com.marketing.generator.common.BusinessException;
import com.marketing.generator.dto.aitoearn.PublishResultVO;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AitoEarnPublishServiceTest {

    @Mock
    private AitoEarnClient client;
    @InjectMocks
    private AitoEarnPublishService service;

    @Test
    void parseResults_extractsMetricsFromAlternativeKeysAndRawJson() {
        String data = "[{\"flowId\":100,\"platform\":\"xiaohongshu\",\"status\":\"success\","
                + "\"postUrl\":\"http://x\",\"views\":1000,\"likes\":50,\"cost\":\"12.50\"}]";
        when(client.get(anyString(), any(), anyLong())).thenReturn("resp");
        when(client.parseData("resp")).thenReturn(data);

        List<PublishResultVO> list = service.getFlowStatus(100L, 9L);

        assertEquals(1, list.size());
        PublishResultVO vo = list.get(0);
        assertEquals("xiaohongshu", vo.getPlatform());
        assertEquals(1000L, vo.getImpressions());   // views 映射
        assertEquals(50L, vo.getLikes());
        assertEquals(new BigDecimal("12.50"), vo.getSpend());  // cost 映射
        assertNull(vo.getComments());
        assertNull(vo.getRevenue());
        assertNotNull(vo.getRawJson());
        assertTrue(vo.getRawJson().contains("xiaohongshu"));
    }

    @Test
    void parseResults_toleratesMissingMetricFieldsWithoutBreaking() {
        String data = "[{\"id\":1,\"platform\":\"douyin\",\"status\":\"success\"}]";
        when(client.get(anyString(), any(), anyLong())).thenReturn("resp");
        when(client.parseData("resp")).thenReturn(data);

        PublishResultVO vo = service.getFlowStatus(1L, 9L).get(0);

        assertEquals(1L, vo.getFlowId());   // id 兜底
        assertEquals("douyin", vo.getPlatform());
        assertNull(vo.getImpressions());
        assertNull(vo.getLikes());
        assertNull(vo.getSpend());
    }

    @Test
    void parseResults_ignoresUnparseableNumericValues() {
        String data = "[{\"flowId\":2,\"platform\":\"xhs\",\"views\":\"not-a-number\",\"likes\":3}]";
        when(client.get(anyString(), any(), anyLong())).thenReturn("resp");
        when(client.parseData("resp")).thenReturn(data);

        PublishResultVO vo = service.getFlowStatus(2L, 9L).get(0);
        assertNull(vo.getImpressions());
        assertEquals(3L, vo.getLikes());
    }

    @Test
    void getFlowStatus_nullFlowId_throwsBusinessException() {
        assertThrows(BusinessException.class, () -> service.getFlowStatus(null, 9L));
    }
}
