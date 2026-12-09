package com.marketing.generator.service.impl;

import com.marketing.generator.entity.KbSegment;
import com.marketing.generator.integration.ZhipuEmbeddingClient;
import com.marketing.generator.mapper.KbSegmentMapper;
import com.marketing.generator.service.RAGRetrievalService;
import com.marketing.generator.service.VectorStoreService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * RAG 混合检索：
 * <ul>
 *   <li>向量召回（Qdrant）+ 关键词召回（MySQL FULLTEXT ngram）</li>
 *   <li>RRF 融合排序（k=60）</li>
 *   <li>轻量 rerank：问题与片段的中文 bigram 覆盖率加权</li>
 *   <li>向量相似度阈值过滤，避免低相关结果</li>
 *   <li>返回片段携带 docId/docTitle/segmentIndex，可直接作为引用</li>
 * </ul>
 * 向量化失败时降级为纯关键词检索，不再直接返回空结果。
 */
@Slf4j
@Service
public class RAGRetrievalServiceImpl implements RAGRetrievalService {

    private static final int DEFAULT_TOP_K = 5;
    private static final int RRF_K = 60;
    private static final float MIN_VECTOR_SCORE = 0.2f;
    private static final double RERANK_WEIGHT = 0.02;
    private static final int RECALL_MULTIPLIER = 3;

    private final ZhipuEmbeddingClient zhipuEmbeddingClient;
    private final VectorStoreService vectorStoreService;
    private final KbSegmentMapper kbSegmentMapper;

    public RAGRetrievalServiceImpl(ZhipuEmbeddingClient zhipuEmbeddingClient,
                                   VectorStoreService vectorStoreService,
                                   KbSegmentMapper kbSegmentMapper) {
        this.zhipuEmbeddingClient = zhipuEmbeddingClient;
        this.vectorStoreService = vectorStoreService;
        this.kbSegmentMapper = kbSegmentMapper;
    }

    @Override
    public List<KbSegment> retrieve(String question, Long userId, int topK) {
        if (question == null || question.isBlank()) {
            return new ArrayList<>();
        }
        int limit = topK > 0 ? topK : DEFAULT_TOP_K;
        int recall = Math.max(limit * RECALL_MULTIPLIER, limit);

        List<KbSegment> vectorHits = vectorRecall(question, userId, recall);
        List<KbSegment> keywordHits = keywordRecall(question, userId, recall);

        Map<Long, FusedSegment> fused = new LinkedHashMap<>();
        for (int i = 0; i < vectorHits.size(); i++) {
            KbSegment seg = vectorHits.get(i);
            if (seg.getId() == null) {
                continue;
            }
            FusedSegment item = fused.computeIfAbsent(seg.getId(), id -> new FusedSegment(seg));
            item.vectorScore = seg.getScore() == null ? 0f : seg.getScore();
            item.rrf += 1.0 / (RRF_K + i + 1);
            item.inVector = true;
        }
        for (int i = 0; i < keywordHits.size(); i++) {
            KbSegment seg = keywordHits.get(i);
            if (seg.getId() == null) {
                continue;
            }
            FusedSegment item = fused.computeIfAbsent(seg.getId(), id -> new FusedSegment(seg));
            item.rrf += 1.0 / (RRF_K + i + 1);
            item.inKeyword = true;
            enrich(item.segment, seg);
        }

        Set<String> questionGrams = bigrams(question);
        List<FusedSegment> ranked = fused.values().stream()
                .filter(item -> item.inKeyword || item.vectorScore >= MIN_VECTOR_SCORE)
                .peek(item -> item.finalScore = item.rrf
                        + RERANK_WEIGHT * overlapRatio(questionGrams, item.segment.getContent()))
                .sorted(Comparator.comparingDouble((FusedSegment item) -> item.finalScore).reversed())
                .limit(limit)
                .collect(Collectors.toList());

        List<KbSegment> results = new ArrayList<>(ranked.size());
        for (FusedSegment item : ranked) {
            item.segment.setScore((float) item.finalScore);
            results.add(item.segment);
        }
        return results;
    }

    private List<KbSegment> vectorRecall(String question, Long userId, int recall) {
        try {
            List<Float> embedding = zhipuEmbeddingClient.embed(question);
            if (embedding == null || embedding.isEmpty()) {
                return new ArrayList<>();
            }
            float[] vector = new float[embedding.size()];
            for (int i = 0; i < embedding.size(); i++) {
                vector[i] = embedding.get(i);
            }
            List<KbSegment> hits = vectorStoreService.search(vector, recall, userId);
            return hits == null ? new ArrayList<>() : hits;
        } catch (Exception e) {
            log.warn("RAG 向量召回失败，降级为关键词检索: {}", e.getMessage());
            return new ArrayList<>();
        }
    }

    private List<KbSegment> keywordRecall(String question, Long userId, int recall) {
        if (userId == null || !StringUtils.hasText(question)) {
            return new ArrayList<>();
        }
        try {
            List<KbSegment> hits = kbSegmentMapper.searchByKeyword(userId, question, recall);
            return hits == null ? new ArrayList<>() : hits;
        } catch (Exception e) {
            log.warn("RAG 关键词召回失败: {}", e.getMessage());
            return new ArrayList<>();
        }
    }

    private void enrich(KbSegment target, KbSegment source) {
        if (target.getDocId() == null) {
            target.setDocId(source.getDocId());
        }
        if (target.getDocTitle() == null) {
            target.setDocTitle(source.getDocTitle());
        }
        if (target.getSegmentIndex() == null) {
            target.setSegmentIndex(source.getSegmentIndex());
        }
        if (target.getContent() == null) {
            target.setContent(source.getContent());
        }
    }

    /**
     * 中文按 2-gram，英文按单词切分，用于轻量 rerank。
     */
    static Set<String> bigrams(String text) {
        if (!StringUtils.hasText(text)) {
            return Set.of();
        }
        String normalized = text.replaceAll("\\s+", "");
        Set<String> grams = new java.util.LinkedHashSet<>();
        for (int i = 0; i + 2 <= normalized.length(); i++) {
            grams.add(normalized.substring(i, i + 2));
        }
        if (grams.isEmpty()) {
            grams.add(normalized);
        }
        return grams;
    }

    static double overlapRatio(Set<String> questionGrams, String content) {
        if (questionGrams.isEmpty() || !StringUtils.hasText(content)) {
            return 0;
        }
        int hit = 0;
        for (String gram : questionGrams) {
            if (content.contains(gram)) {
                hit++;
            }
        }
        return (double) hit / questionGrams.size();
    }

    private static final class FusedSegment {
        private final KbSegment segment;
        private double rrf;
        private float vectorScore;
        private boolean inVector;
        private boolean inKeyword;
        private double finalScore;

        private FusedSegment(KbSegment segment) {
            this.segment = segment;
        }
    }
}
