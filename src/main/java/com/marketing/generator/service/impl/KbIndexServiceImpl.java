package com.marketing.generator.service.impl;

import cn.hutool.json.JSONUtil;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.marketing.generator.entity.KbDocument;
import com.marketing.generator.entity.KbSegment;
import com.marketing.generator.mapper.KbDocumentMapper;
import com.marketing.generator.mapper.KbSegmentMapper;
import com.marketing.generator.integration.ZhipuEmbeddingClient;
import com.marketing.generator.service.KbIndexService;
import com.marketing.generator.service.VectorStoreService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

@Slf4j
@Service
public class KbIndexServiceImpl implements KbIndexService {

    private final KbDocumentMapper kbDocumentMapper;
    private final KbSegmentMapper kbSegmentMapper;
    private final ZhipuEmbeddingClient zhipuEmbeddingClient;
    private final VectorStoreService vectorStoreService;

    public KbIndexServiceImpl(KbDocumentMapper kbDocumentMapper,
                               KbSegmentMapper kbSegmentMapper,
                               ZhipuEmbeddingClient zhipuEmbeddingClient,
                               VectorStoreService vectorStoreService) {
        this.kbDocumentMapper = kbDocumentMapper;
        this.kbSegmentMapper = kbSegmentMapper;
        this.zhipuEmbeddingClient = zhipuEmbeddingClient;
        this.vectorStoreService = vectorStoreService;
    }

    @Override
    @Async("videoTaskExecutor")
    public void indexDocument(Long docId) {
        KbDocument doc = kbDocumentMapper.selectById(docId);
        if (doc == null) {
            return;
        }
        try {
            List<KbSegment> segments = kbSegmentMapper.selectList(
                    new LambdaQueryWrapper<KbSegment>()
                            .eq(KbSegment::getDocId, docId)
                            .orderByAsc(KbSegment::getSegmentIndex));
            if (segments.isEmpty()) {
                markFailed(docId, "无分段可索引");
                return;
            }

            List<float[]> vectors = new ArrayList<>(segments.size());
            for (KbSegment seg : segments) {
                List<Float> embedding = zhipuEmbeddingClient.embed(seg.getContent());
                float[] vec = new float[embedding.size()];
                for (int i = 0; i < embedding.size(); i++) {
                    vec[i] = embedding.get(i);
                }
                vectors.add(vec);

                KbSegment update = new KbSegment();
                update.setId(seg.getId());
                update.setVectorEmbedding(JSONUtil.toJsonStr(embedding));
                update.setVectorId(String.valueOf(seg.getId()));
                kbSegmentMapper.updateById(update);
            }

            vectorStoreService.upsertPoints(segments, vectors, doc.getUserId(), doc.getTitle());

            KbDocument done = new KbDocument();
            done.setId(docId);
            done.setIndexStatus(3);
            done.setIndexedAt(LocalDateTime.now());
            done.setIndexError(null);
            // 首次索引为 v1，之后每次重建 +1，便于检索结果标注版本
            int currentVersion = doc.getDocVersion() == null ? 0 : doc.getDocVersion();
            done.setDocVersion(doc.getIndexedAt() == null ? Math.max(1, currentVersion) : currentVersion + 1);
            kbDocumentMapper.updateById(done);
            log.info("文档[{}] 索引完成，共 {} 段", docId, segments.size());
        } catch (Exception e) {
            log.error("文档[{}] 索引失败", docId, e);
            markFailed(docId, "索引失败: " + e.getMessage());
        }
    }

    private void markFailed(Long docId, String reason) {
        KbDocument update = new KbDocument();
        update.setId(docId);
        update.setIndexStatus(4);
        update.setIndexError(reason);
        kbDocumentMapper.updateById(update);
    }
}
