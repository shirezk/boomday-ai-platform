package com.marketing.generator;

import com.marketing.generator.entity.KbSegment;
import com.marketing.generator.integration.ZhipuEmbeddingClient;
import com.marketing.generator.mapper.KbSegmentMapper;
import com.marketing.generator.service.VectorStoreService;
import com.marketing.generator.service.impl.RAGRetrievalServiceImpl;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class RAGRetrievalServiceImplTest {

    @Mock
    private ZhipuEmbeddingClient embeddingClient;
    @Mock
    private VectorStoreService vectorStoreService;
    @Mock
    private KbSegmentMapper kbSegmentMapper;

    private RAGRetrievalServiceImpl service;

    @BeforeEach
    void setUp() {
        service = new RAGRetrievalServiceImpl(embeddingClient, vectorStoreService, kbSegmentMapper);
    }

    @Test
    void fallsBackToKeywordWhenEmbeddingFails() {
        when(embeddingClient.embed("测试问题")).thenThrow(new IllegalStateException("embedding down"));
        when(kbSegmentMapper.searchByKeyword(eq(10L), eq("测试问题"), anyInt()))
                .thenReturn(List.of(segment(1L, "alpha")));

        List<KbSegment> result = service.retrieve("测试问题", 10L, 5);

        assertEquals(1, result.size());
        assertEquals(1L, result.get(0).getId());
    }

    @Test
    void fusesVectorAndKeywordHits() {
        when(embeddingClient.embed("测试问题")).thenReturn(List.of(0.1f, 0.2f));
        KbSegment vectorTop = segment(1L, "alpha");
        vectorTop.setScore(0.9f);
        KbSegment vectorLow = segment(2L, "beta");
        vectorLow.setScore(0.3f);
        when(vectorStoreService.search(any(float[].class), anyInt(), eq(10L)))
                .thenReturn(List.of(vectorTop, vectorLow));
        when(kbSegmentMapper.searchByKeyword(eq(10L), eq("测试问题"), anyInt()))
                .thenReturn(List.of(segment(2L, "beta")));

        List<KbSegment> result = service.retrieve("测试问题", 10L, 5);

        assertEquals(2, result.size());
        assertEquals(2L, result.get(0).getId(), "同时命中向量与关键词的结果应排在前面");
    }

    @Test
    void filtersLowScoreVectorOnlyHits() {
        when(embeddingClient.embed("测试问题")).thenReturn(List.of(0.1f));
        KbSegment low = segment(3L, "gamma");
        low.setScore(0.05f);
        when(vectorStoreService.search(any(float[].class), anyInt(), anyLong()))
                .thenReturn(List.of(low));
        when(kbSegmentMapper.searchByKeyword(anyLong(), any(), anyInt())).thenReturn(List.of());

        List<KbSegment> result = service.retrieve("测试问题", 10L, 5);

        assertTrue(result.isEmpty());
    }

    private KbSegment segment(Long id, String content) {
        KbSegment segment = new KbSegment();
        segment.setId(id);
        segment.setDocId(100L + id);
        segment.setSegmentIndex(id.intValue());
        segment.setContent(content);
        segment.setDocTitle("doc-" + id);
        return segment;
    }
}
