package com.marketing.generator.service.impl;

import cn.hutool.json.JSONObject;
import cn.hutool.json.JSONUtil;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.marketing.generator.common.BusinessException;
import com.marketing.generator.dto.draft.DraftVO;
import com.marketing.generator.dto.draft.SaveDraftDTO;
import com.marketing.generator.entity.ContentDraft;
import com.marketing.generator.entity.PublishFlow;
import com.marketing.generator.entity.PublishRecord;
import com.marketing.generator.mapper.ContentDraftMapper;
import com.marketing.generator.mapper.PublishFlowMapper;
import com.marketing.generator.mapper.PublishRecordMapper;
import com.marketing.generator.service.DraftService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.LocalDateTime;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * 内容草稿服务实现。
 *  - 列表：按 user_id 过滤，可选 keyword 模糊 title，按 last_edited_at desc 排序
 *  - 详情/删除：校验 user_id 权限
 *  - 保存：id 为空新建，非空先校验 user_id 再更新
 */
@Slf4j
@Service
public class DraftServiceImpl implements DraftService {

    private final ContentDraftMapper contentDraftMapper;
    private final PublishFlowMapper publishFlowMapper;
    private final PublishRecordMapper publishRecordMapper;

    public DraftServiceImpl(ContentDraftMapper contentDraftMapper,
                            PublishFlowMapper publishFlowMapper,
                            PublishRecordMapper publishRecordMapper) {
        this.contentDraftMapper = contentDraftMapper;
        this.publishFlowMapper = publishFlowMapper;
        this.publishRecordMapper = publishRecordMapper;
    }

    @Override
    public Page<DraftVO> listDrafts(Long userId, String keyword, int page, int size) {
        Page<ContentDraft> modelPage = new Page<>(page <= 0 ? 1 : page, size <= 0 ? 10 : size);
        LambdaQueryWrapper<ContentDraft> wrapper = new LambdaQueryWrapper<ContentDraft>()
                .eq(ContentDraft::getUserId, userId)
                .orderByDesc(ContentDraft::getLastEditedAt)
                .orderByDesc(ContentDraft::getId);
        if (StringUtils.hasText(keyword)) {
            wrapper.like(ContentDraft::getTitle, keyword.trim());
        }
        contentDraftMapper.selectPage(modelPage, wrapper);

        Page<DraftVO> result = new Page<>(modelPage.getCurrent(), modelPage.getSize(), modelPage.getTotal());
        List<ContentDraft> records = modelPage.getRecords();
        if (records == null || records.isEmpty()) {
            result.setRecords(Collections.emptyList());
            return result;
        }
        List<DraftVO> vos = records.stream().map(DraftVO::from).collect(Collectors.toList());
        applyPublishStatus(userId, records, vos);
        result.setRecords(vos);
        return result;
    }

    @Override
    public DraftVO getDraft(Long id, Long userId) {
        ContentDraft draft = requireOwnedDraft(id, userId);
        DraftVO vo = DraftVO.from(draft);
        if (vo != null) {
            applyPublishStatus(userId, Collections.singletonList(draft), Collections.singletonList(vo));
        }
        return vo;
    }

    /**
     * 根据草稿 content 中记录的生成任务ID，关联发布流补齐「已发布 / 原帖」状态。
     * 判定依据全部来自现有草稿与发布数据，不额外造字段。
     */
    private void applyPublishStatus(Long userId, List<ContentDraft> drafts, List<DraftVO> vos) {
        Map<Long, Long> taskIdByDraft = new HashMap<>();
        Set<Long> taskIds = new LinkedHashSet<>();
        for (ContentDraft draft : drafts) {
            Long taskId = extractTaskId(draft.getContent());
            if (taskId != null) {
                taskIdByDraft.put(draft.getId(), taskId);
                taskIds.add(taskId);
            }
        }
        if (taskIds.isEmpty()) {
            return;
        }
        List<PublishFlow> flows = publishFlowMapper.selectList(new LambdaQueryWrapper<PublishFlow>()
                .eq(PublishFlow::getUserId, userId)
                .in(PublishFlow::getGenTaskId, taskIds)
                .orderByDesc(PublishFlow::getId));
        if (flows == null || flows.isEmpty()) {
            return;
        }
        // 同一生成任务可能多次发布，取最新一条
        Map<Long, PublishFlow> flowByTask = new HashMap<>();
        Set<Long> flowIds = new LinkedHashSet<>();
        for (PublishFlow flow : flows) {
            flowByTask.putIfAbsent(flow.getGenTaskId(), flow);
            flowIds.add(flow.getId());
        }
        List<PublishRecord> records = publishRecordMapper.selectList(new LambdaQueryWrapper<PublishRecord>()
                .in(PublishRecord::getFlowId, flowIds)
                .orderByDesc(PublishRecord::getId));
        Map<Long, String> successUrlByFlow = new HashMap<>();
        if (records != null) {
            for (PublishRecord record : records) {
                if ("success".equalsIgnoreCase(record.getStatus())
                        && StringUtils.hasText(record.getPostUrl())) {
                    successUrlByFlow.putIfAbsent(record.getFlowId(), record.getPostUrl());
                }
            }
        }
        for (DraftVO vo : vos) {
            Long taskId = taskIdByDraft.get(vo.getId());
            if (taskId == null) {
                continue;
            }
            PublishFlow flow = flowByTask.get(taskId);
            if (flow == null) {
                continue;
            }
            vo.setPublishFlowId(flow.getId());
            String postUrl = successUrlByFlow.get(flow.getId());
            vo.setPostUrl(postUrl);
            vo.setPublished(postUrl != null
                    || "completed".equalsIgnoreCase(flow.getStatus())
                    || "partial_success".equalsIgnoreCase(flow.getStatus()));
        }
    }

    /**
     * 从草稿 content JSON 中提取生成任务ID（result.taskId / genTaskId / taskId）。
     */
    private Long extractTaskId(String content) {
        if (!StringUtils.hasText(content)) {
            return null;
        }
        try {
            JSONObject json = JSONUtil.parseObj(content);
            Long taskId = toLong(json.get("genTaskId"));
            if (taskId == null) {
                taskId = toLong(json.get("taskId"));
            }
            if (taskId == null) {
                Object result = json.get("result");
                if (result instanceof JSONObject) {
                    taskId = toLong(((JSONObject) result).get("taskId"));
                } else if (result instanceof CharSequence) {
                    taskId = toLong(JSONUtil.parseObj(result.toString()).get("taskId"));
                }
            }
            return taskId;
        } catch (Exception e) {
            return null;
        }
    }

    private Long toLong(Object value) {
        if (value == null) {
            return null;
        }
        if (value instanceof Number) {
            return ((Number) value).longValue();
        }
        try {
            return Long.parseLong(String.valueOf(value).trim());
        } catch (Exception e) {
            return null;
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Long saveDraft(SaveDraftDTO dto, Long userId) {
        if (dto == null) {
            throw new BusinessException(400, "草稿内容不能为空");
        }
        if (dto.getId() != null) {
            // 更新：先校验归属
            ContentDraft existing = requireOwnedDraft(dto.getId(), userId);
            ContentDraft update = new ContentDraft();
            update.setId(existing.getId());
            update.setTitle(dto.getTitle());
            update.setContent(dto.getContent());
            update.setPlatform(dto.getPlatform());
            update.setLastEditedAt(LocalDateTime.now());
            contentDraftMapper.updateById(update);
            log.info("更新草稿 id={}, userId={}", existing.getId(), userId);
            return existing.getId();
        }
        // 新建
        ContentDraft draft = new ContentDraft();
        draft.setUserId(userId);
        draft.setTitle(dto.getTitle());
        draft.setContent(dto.getContent());
        draft.setPlatform(dto.getPlatform());
        draft.setLastEditedAt(LocalDateTime.now());
        draft.setCreatedAt(LocalDateTime.now());
        contentDraftMapper.insert(draft);
        log.info("新建草稿 id={}, userId={}", draft.getId(), userId);
        return draft.getId();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void deleteDraft(Long id, Long userId) {
        ContentDraft draft = requireOwnedDraft(id, userId);
        contentDraftMapper.deleteById(draft.getId());
        log.info("删除草稿 id={}, userId={}", id, userId);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void batchDelete(List<Long> ids, Long userId) {
        if (ids == null || ids.isEmpty()) {
            return;
        }
        // 仅删除属于当前用户的草稿
        LambdaQueryWrapper<ContentDraft> wrapper = new LambdaQueryWrapper<ContentDraft>()
                .in(ContentDraft::getId, ids)
                .eq(ContentDraft::getUserId, userId);
        int deleted = contentDraftMapper.delete(wrapper);
        log.info("批量删除草稿 ids={}, userId={}, 实际删除数={}", ids, userId, deleted);
    }

    @Override
    public void autoSave(Long userId, String content, String platform, String title) {
        SaveDraftDTO dto = new SaveDraftDTO();
        dto.setTitle(title);
        dto.setContent(content);
        dto.setPlatform(platform);
        // 自动保存始终新建一条草稿记录（不携带 id）
        saveDraft(dto, userId);
        log.info("自动保存草稿 userId={}, platform={}", userId, platform);
    }

    // ---------------- 私有辅助 ----------------

    private ContentDraft requireOwnedDraft(Long id, Long userId) {
        if (id == null) {
            throw new BusinessException(400, "草稿ID不能为空");
        }
        ContentDraft draft = contentDraftMapper.selectById(id);
        if (draft == null) {
            throw new BusinessException(404, "草稿不存在");
        }
        if (!draft.getUserId().equals(userId)) {
            throw new BusinessException(403, "无权操作该草稿");
        }
        return draft;
    }
}
