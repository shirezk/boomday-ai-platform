package com.marketing.generator.workflow;

import cn.hutool.json.JSONUtil;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.marketing.generator.entity.WorkflowArtifact;
import com.marketing.generator.mapper.WorkflowArtifactMapper;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 工作流产物读写与视图转换。
 */
@Service
public class WorkflowArtifactService {

    private final WorkflowArtifactMapper artifactMapper;

    public WorkflowArtifactService(WorkflowArtifactMapper artifactMapper) {
        this.artifactMapper = artifactMapper;
    }

    public List<WorkflowArtifact> saveAll(Long runId, Long stepId, List<WorkflowArtifactDraft> drafts) {
        List<WorkflowArtifact> saved = new ArrayList<>();
        if (drafts == null) {
            return saved;
        }
        for (WorkflowArtifactDraft draft : drafts) {
            int version = nextVersion(runId, stepId, draft.getType(), draft.getTitle());
            WorkflowArtifact artifact = new WorkflowArtifact();
            artifact.setRunId(runId);
            artifact.setStepId(stepId);
            artifact.setArtifactType(draft.getType());
            artifact.setTitle(draft.getTitle());
            artifact.setContent(draft.getContent());
            artifact.setUrl(draft.getUrl());
            artifact.setCoverUrl(draft.getCoverUrl());
            artifact.setMimeType(draft.getMimeType());
            artifact.setMetaJson(draft.getMeta() == null || draft.getMeta().isEmpty()
                    ? null : JSONUtil.toJsonStr(draft.getMeta()));
            artifact.setStatus("ready");
            artifact.setVersion(version);
            artifact.setCreatedAt(LocalDateTime.now());
            artifactMapper.insert(artifact);
            saved.add(artifact);
        }
        return saved;
    }

    public List<WorkflowArtifact> list(Long runId) {
        return artifactMapper.selectList(new LambdaQueryWrapper<WorkflowArtifact>()
                .eq(WorkflowArtifact::getRunId, runId)
                .ne(WorkflowArtifact::getStatus, "superseded")
                .orderByAsc(WorkflowArtifact::getId));
    }

    /**
     * 基于已有产物生成新版本：旧版本标记 superseded，不覆盖历史内容。
     */
    public WorkflowArtifact newVersion(WorkflowArtifact base, String content, String url,
                                       String coverUrl, String mimeType, Map<String, Object> meta) {
        int version = nextVersion(base.getRunId(), base.getStepId(), base.getArtifactType(), base.getTitle());
        WorkflowArtifact artifact = new WorkflowArtifact();
        artifact.setRunId(base.getRunId());
        artifact.setStepId(base.getStepId());
        artifact.setArtifactType(base.getArtifactType());
        artifact.setTitle(base.getTitle());
        artifact.setContent(content);
        artifact.setUrl(url);
        artifact.setCoverUrl(coverUrl);
        artifact.setMimeType(mimeType);
        artifact.setMetaJson(meta == null || meta.isEmpty() ? base.getMetaJson() : JSONUtil.toJsonStr(meta));
        artifact.setStatus("ready");
        artifact.setVersion(version);
        artifact.setCreatedAt(LocalDateTime.now());
        artifactMapper.insert(artifact);
        return artifact;
    }

    public List<WorkflowArtifact> listVersions(Long runId, Long artifactId) {
        WorkflowArtifact base = artifactMapper.selectById(artifactId);
        if (base == null || !runId.equals(base.getRunId())) {
            return List.of();
        }
        return artifactMapper.selectList(new LambdaQueryWrapper<WorkflowArtifact>()
                .eq(WorkflowArtifact::getRunId, runId)
                .eq(WorkflowArtifact::getStepId, base.getStepId())
                .eq(WorkflowArtifact::getArtifactType, base.getArtifactType())
                .eq(WorkflowArtifact::getTitle, base.getTitle())
                .orderByDesc(WorkflowArtifact::getVersion));
    }

    private int nextVersion(Long runId, Long stepId, String type, String title) {
        WorkflowArtifact last = artifactMapper.selectOne(new LambdaQueryWrapper<WorkflowArtifact>()
                .eq(WorkflowArtifact::getRunId, runId)
                .eq(WorkflowArtifact::getStepId, stepId)
                .eq(WorkflowArtifact::getArtifactType, type)
                .eq(WorkflowArtifact::getTitle, title)
                .orderByDesc(WorkflowArtifact::getVersion)
                .last("LIMIT 1"));
        if (last == null) {
            return 1;
        }
        WorkflowArtifact update = new WorkflowArtifact();
        update.setStatus("superseded");
        artifactMapper.update(update, new LambdaUpdateWrapper<WorkflowArtifact>()
                .eq(WorkflowArtifact::getRunId, runId)
                .eq(WorkflowArtifact::getStepId, stepId)
                .eq(WorkflowArtifact::getArtifactType, type)
                .eq(WorkflowArtifact::getTitle, title)
                .ne(WorkflowArtifact::getStatus, "superseded"));
        return last.getVersion() == null ? 2 : last.getVersion() + 1;
    }

    public List<WorkflowArtifact> listByStep(Long stepId) {
        return artifactMapper.selectList(new LambdaQueryWrapper<WorkflowArtifact>()
                .eq(WorkflowArtifact::getStepId, stepId)
                .orderByAsc(WorkflowArtifact::getId));
    }

    public WorkflowArtifact get(Long id) {
        return artifactMapper.selectById(id);
    }

    public WorkflowDtos.ArtifactVO toVO(WorkflowArtifact artifact) {
        WorkflowDtos.ArtifactVO vo = new WorkflowDtos.ArtifactVO();
        vo.setId(artifact.getId());
        vo.setStepId(artifact.getStepId());
        vo.setType(artifact.getArtifactType());
        vo.setTitle(artifact.getTitle());
        vo.setContent(artifact.getContent());
        vo.setUrl(artifact.getUrl());
        vo.setCoverUrl(artifact.getCoverUrl());
        vo.setMimeType(artifact.getMimeType());
        vo.setStatus(artifact.getStatus());
        vo.setVersion(artifact.getVersion());
        vo.setCreatedAt(artifact.getCreatedAt());
        vo.setMeta(parseMeta(artifact.getMetaJson()));
        return vo;
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> parseMeta(String json) {
        if (!StringUtils.hasText(json)) {
            return new LinkedHashMap<>();
        }
        try {
            return JSONUtil.toBean(json, Map.class);
        } catch (Exception e) {
            return new LinkedHashMap<>();
        }
    }
}
