package com.marketing.generator.service.impl;

import com.marketing.generator.common.BusinessException;
import com.marketing.generator.entity.KbSegment;
import com.marketing.generator.service.VectorStoreService;
import io.qdrant.client.QdrantClient;
import io.qdrant.client.grpc.Collections;
import io.qdrant.client.grpc.JsonWithInt;
import io.qdrant.client.grpc.Points;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutionException;
import java.util.stream.Collectors;

import static io.qdrant.client.ConditionFactory.matchKeyword;
import static io.qdrant.client.PointIdFactory.id;
import static io.qdrant.client.ValueFactory.value;
import static io.qdrant.client.VectorsFactory.vectors;

/**
 * Qdrant 向量数据库存取实现。
 * collection 名由配置 qdrant.collection-name 指定，距离度量使用余弦相似度。
 */
@Slf4j
@Service
public class VectorStoreServiceImpl implements VectorStoreService {

    private final QdrantClient qdrantClient;

    @Value("${qdrant.collection-name}")
    private String collectionName;

    public VectorStoreServiceImpl(QdrantClient qdrantClient) {
        this.qdrantClient = qdrantClient;
    }

    @Override
    public void ensureCollection(int dimension) {
        try {
            List<String> collections = qdrantClient.listCollectionsAsync().get();
            if (collections != null && collections.contains(collectionName)) {
                return;
            }
            Collections.VectorParams params = Collections.VectorParams.newBuilder()
                    .setSize(dimension)
                    .setDistance(Collections.Distance.Cosine)
                    .build();
            qdrantClient.createCollectionAsync(collectionName, params).get();
            log.info("Qdrant collection [{}] created, dimension={}", collectionName, dimension);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new BusinessException(500, "创建 Qdrant collection 被中断");
        } catch (ExecutionException e) {
            throw new BusinessException(500, "创建 Qdrant collection 失败: " + safeMessage(e));
        }
    }

    @Override
    public void upsertPoints(List<KbSegment> segments, List<float[]> vectors, Long userId, String docTitle) {
        if (segments == null || vectors == null || segments.isEmpty()) {
            return;
        }
        if (segments.size() != vectors.size()) {
            throw new BusinessException(500, "分段数量与向量数量不一致");
        }
        ensureCollection(vectors.get(0).length);

        String userIdStr = String.valueOf(userId);
        String titleStr = docTitle == null ? "" : docTitle;
        List<Points.PointStruct> points = new ArrayList<>(segments.size());
        for (int i = 0; i < segments.size(); i++) {
            KbSegment seg = segments.get(i);
            float[] vec = vectors.get(i);
            Map<String, JsonWithInt.Value> payload = new HashMap<>();
            payload.put("segment_id", value(seg.getId()));
            payload.put("doc_id", value(String.valueOf(seg.getDocId())));
            payload.put("user_id", value(userIdStr));
            payload.put("doc_title", value(titleStr));
            payload.put("content", value(seg.getContent() == null ? "" : seg.getContent()));
            Points.PointStruct point = Points.PointStruct.newBuilder()
                    .setId(id(seg.getId()))
                    .setVectors(vectors(vec))
                    .putAllPayload(payload)
                    .build();
            points.add(point);
        }
        try {
            qdrantClient.upsertAsync(collectionName, points).get();
            log.info("Upserted {} points to Qdrant collection [{}]", points.size(), collectionName);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new BusinessException(500, "Qdrant upsert 被中断");
        } catch (ExecutionException e) {
            throw new BusinessException(500, "Qdrant upsert 失败: " + safeMessage(e));
        }
    }

    @Override
    public List<KbSegment> search(float[] queryVector, int topK, Long userId) {
        ensureCollection(queryVector.length);

        List<Float> vectorList = new ArrayList<>(queryVector.length);
        for (float v : queryVector) {
            vectorList.add(v);
        }

        Points.SearchPoints.Builder builder = Points.SearchPoints.newBuilder()
                .setCollectionName(collectionName)
                .addAllVector(vectorList)
                .setLimit(topK)
                .setWithPayload(Points.WithPayloadSelector.newBuilder().setEnable(true).build());

        if (userId != null) {
            builder.setFilter(Points.Filter.newBuilder()
                    .addMust(matchKeyword("user_id", String.valueOf(userId)))
                    .build());
        }

        try {
            List<Points.ScoredPoint> scoredPoints = qdrantClient.searchAsync(builder.build()).get();
            if (scoredPoints == null || scoredPoints.isEmpty()) {
                return new ArrayList<>();
            }
            return scoredPoints.stream().map(VectorStoreServiceImpl::toSegment).collect(Collectors.toList());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new BusinessException(500, "Qdrant search 被中断");
        } catch (ExecutionException e) {
            throw new BusinessException(500, "Qdrant search 失败: " + safeMessage(e));
        }
    }

    @Override
    public void deleteByDocumentId(Long docId) {
        Points.Filter filter = Points.Filter.newBuilder()
                .addMust(matchKeyword("doc_id", String.valueOf(docId)))
                .build();
        try {
            qdrantClient.deleteAsync(collectionName, filter).get();
            log.info("Deleted points by doc_id={} from Qdrant", docId);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new BusinessException(500, "Qdrant delete 被中断");
        } catch (ExecutionException e) {
            throw new BusinessException(500, "Qdrant delete 失败: " + safeMessage(e));
        }
    }

    private static KbSegment toSegment(Points.ScoredPoint sp) {
        KbSegment seg = new KbSegment();
        if (sp.hasId()) {
            seg.setId(sp.getId().getNum());
        }
        Map<String, JsonWithInt.Value> payload = sp.getPayload();
        if (payload != null) {
            JsonWithInt.Value segIdVal = payload.get("segment_id");
            if (segIdVal != null && seg.getId() == null) {
                seg.setId(segIdVal.getIntegerValue());
            }
            JsonWithInt.Value docIdVal = payload.get("doc_id");
            if (docIdVal != null) {
                try {
                    seg.setDocId(Long.parseLong(docIdVal.getStringValue()));
                } catch (NumberFormatException ignored) {
                }
            }
            JsonWithInt.Value contentVal = payload.get("content");
            if (contentVal != null) {
                seg.setContent(contentVal.getStringValue());
            }
            JsonWithInt.Value docTitleVal = payload.get("doc_title");
            if (docTitleVal != null) {
                seg.setDocTitle(docTitleVal.getStringValue());
            }
        }
        seg.setScore(sp.getScore());
        return seg;
    }

    private static String safeMessage(Throwable e) {
        Throwable cause = e.getCause();
        return cause != null ? cause.getMessage() : e.getMessage();
    }
}
