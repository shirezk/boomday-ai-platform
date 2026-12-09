package com.marketing.generator.service.impl;

import cn.hutool.json.JSONUtil;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.marketing.generator.common.BusinessException;
import com.marketing.generator.dto.CaseImportDTO;
import com.marketing.generator.dto.CaseVO;
import com.marketing.generator.entity.CaseEmbedding;
import com.marketing.generator.entity.CaseLibrary;
import com.marketing.generator.integration.ZhipuEmbeddingClient;
import com.marketing.generator.mapper.CaseEmbeddingMapper;
import com.marketing.generator.mapper.CaseLibraryMapper;
import com.marketing.generator.service.CaseService;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

@Service
public class CaseServiceImpl implements CaseService {

    private static final int DEFAULT_TOP_K = 4;
    private static final double VECTOR_WEIGHT = 0.7;
    private static final double KEYWORD_WEIGHT = 0.3;
    private static final int CONTENT_PREVIEW_LENGTH = 200;
    private static final Pattern TOKEN_PATTERN = Pattern.compile("[\\u4e00-\\u9fa5]|[a-zA-Z0-9]+");

    private final CaseLibraryMapper caseLibraryMapper;
    private final CaseEmbeddingMapper caseEmbeddingMapper;
    private final ZhipuEmbeddingClient zhipuEmbeddingClient;

    public CaseServiceImpl(CaseLibraryMapper caseLibraryMapper,
                           CaseEmbeddingMapper caseEmbeddingMapper,
                           ZhipuEmbeddingClient zhipuEmbeddingClient) {
        this.caseLibraryMapper = caseLibraryMapper;
        this.caseEmbeddingMapper = caseEmbeddingMapper;
        this.zhipuEmbeddingClient = zhipuEmbeddingClient;
    }

    @Override
    public Long importCase(CaseImportDTO dto) {
        CaseLibrary entity = new CaseLibrary();
        entity.setPlatform(dto.getPlatform());
        entity.setTitle(dto.getTitle());
        entity.setContent(dto.getContent());
        caseLibraryMapper.insert(entity);

        List<Float> vector;
        try {
            vector = zhipuEmbeddingClient.embed(dto.getTitle() + dto.getContent());
        } catch (Exception e) {
            throw new BusinessException(500, "案例向量化失败");
        }
        if (vector == null || vector.isEmpty()) {
            throw new BusinessException(500, "案例向量化失败");
        }

        CaseEmbedding embedding = new CaseEmbedding();
        embedding.setCaseId(entity.getId());
        embedding.setEmbedding(JSONUtil.toJsonStr(vector));
        caseEmbeddingMapper.insert(embedding);
        return entity.getId();
    }

    @Override
    public List<CaseLibrary> search(String platform, String hotTopic, int topK) {
        int limit = topK > 0 ? topK : DEFAULT_TOP_K;
        List<CaseLibrary> cases = caseLibraryMapper.selectByPlatform(platform);
        if (cases == null || cases.isEmpty()) {
            return new ArrayList<>();
        }
        if (!StringUtils.hasText(hotTopic)) {
            return new ArrayList<>();
        }

        List<String> tokens = tokenize(hotTopic);
        List<Float> queryVector = null;
        try {
            queryVector = zhipuEmbeddingClient.embed(hotTopic);
        } catch (Exception ignored) {
            queryVector = null;
        }

        Map<Long, float[]> vectorMap = loadVectorMap(cases);
        boolean vectorAvailable = queryVector != null && !queryVector.isEmpty() && !vectorMap.isEmpty();

        List<ScoredCase> scored = new ArrayList<>();
        for (CaseLibrary c : cases) {
            double kwScore = keywordScore(c, tokens);
            double cosSim = 0.0;
            if (vectorAvailable) {
                float[] v = vectorMap.get(c.getId());
                if (v != null) {
                    cosSim = cosine(queryVector, v);
                }
            }
            double finalScore = vectorAvailable
                    ? VECTOR_WEIGHT * cosSim + KEYWORD_WEIGHT * kwScore
                    : kwScore;
            scored.add(new ScoredCase(c, finalScore));
        }

        scored.sort(Comparator.comparingDouble(ScoredCase::getScore).reversed());
        return scored.stream()
                .limit(limit)
                .map(ScoredCase::getEntity)
                .collect(Collectors.toList());
    }

    @Override
    public Page<CaseVO> page(long current, long size, String platform) {
        Page<CaseLibrary> page = new Page<>(current, size);
        LambdaQueryWrapper<CaseLibrary> wrapper = new LambdaQueryWrapper<>();
        if (StringUtils.hasText(platform)) {
            wrapper.eq(CaseLibrary::getPlatform, platform);
        }
        wrapper.orderByDesc(CaseLibrary::getId);
        caseLibraryMapper.selectPage(page, wrapper);
        Page<CaseVO> result = new Page<>(page.getCurrent(), page.getSize(), page.getTotal());
        result.setRecords(page.getRecords().stream()
                .map(CaseServiceImpl::toVO)
                .collect(Collectors.toList()));
        return result;
    }

    @Override
    public void delete(Long id) {
        CaseLibrary entity = caseLibraryMapper.selectById(id);
        if (entity == null) {
            throw new BusinessException(404, "案例不存在");
        }
        caseLibraryMapper.deleteById(id);
        caseEmbeddingMapper.delete(new LambdaQueryWrapper<CaseEmbedding>()
                .eq(CaseEmbedding::getCaseId, id));
    }

    private Map<Long, float[]> loadVectorMap(List<CaseLibrary> cases) {
        List<Long> ids = cases.stream().map(CaseLibrary::getId).collect(Collectors.toList());
        List<CaseEmbedding> embeddings = caseEmbeddingMapper.selectList(
                new LambdaQueryWrapper<CaseEmbedding>().in(CaseEmbedding::getCaseId, ids));
        Map<Long, float[]> map = new HashMap<>();
        for (CaseEmbedding ce : embeddings) {
            try {
                List<Float> list = JSONUtil.toList(ce.getEmbedding(), Float.class);
                if (list == null || list.isEmpty()) {
                    continue;
                }
                float[] arr = new float[list.size()];
                for (int i = 0; i < list.size(); i++) {
                    arr[i] = list.get(i);
                }
                map.put(ce.getCaseId(), arr);
            } catch (Exception ignored) {
            }
        }
        return map;
    }

    private List<String> tokenize(String text) {
        List<String> tokens = new ArrayList<>();
        Matcher matcher = TOKEN_PATTERN.matcher(text);
        while (matcher.find()) {
            tokens.add(matcher.group());
        }
        return tokens;
    }

    private double keywordScore(CaseLibrary c, List<String> tokens) {
        if (tokens == null || tokens.isEmpty()) {
            return 0.0;
        }
        String hay = (c.getTitle() == null ? "" : c.getTitle())
                + " " + (c.getContent() == null ? "" : c.getContent());
        int hit = 0;
        for (String t : tokens) {
            if (hay.contains(t)) {
                hit++;
            }
        }
        return (double) hit / tokens.size();
    }

    private double cosine(List<Float> a, float[] b) {
        int len = Math.min(a.size(), b.length);
        if (len == 0) {
            return 0.0;
        }
        double dot = 0.0;
        double na = 0.0;
        double nb = 0.0;
        for (int i = 0; i < len; i++) {
            double av = a.get(i);
            double bv = b[i];
            dot += av * bv;
            na += av * av;
            nb += bv * bv;
        }
        if (na == 0.0 || nb == 0.0) {
            return 0.0;
        }
        return dot / (Math.sqrt(na) * Math.sqrt(nb));
    }

    private static CaseVO toVO(CaseLibrary entity) {
        CaseVO vo = new CaseVO();
        vo.setId(entity.getId());
        vo.setPlatform(entity.getPlatform());
        vo.setTitle(entity.getTitle());
        vo.setContent(entity.getContent());
        vo.setBrand(entity.getBrand());
        vo.setTags(entity.getTags());
        vo.setImageUrl(entity.getImageUrl());
        vo.setEnabled(entity.getEnabled());
        vo.setCreateTime(entity.getCreateTime());
        return vo;
    }

    private static final class ScoredCase {
        private final CaseLibrary entity;
        private final double score;

        ScoredCase(CaseLibrary entity, double score) {
            this.entity = entity;
            this.score = score;
        }

        CaseLibrary getEntity() {
            return entity;
        }

        double getScore() {
            return score;
        }
    }
}
