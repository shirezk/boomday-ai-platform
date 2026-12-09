package com.marketing.generator.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.marketing.generator.common.BusinessException;
import com.marketing.generator.dto.TaskFeedbackRequest;
import com.marketing.generator.entity.GenTask;
import com.marketing.generator.entity.TaskFeedback;
import com.marketing.generator.mapper.GenTaskMapper;
import com.marketing.generator.mapper.TaskFeedbackMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.LocalDateTime;
import java.util.Map;
import java.util.Set;

/**
 * 结果反馈：把“有用/无用/有错误”及归因统一落库，供评测集与问题分析使用。
 */
@Service
public class TaskFeedbackService {

    private static final Set<String> RATINGS = Set.of("useful", "useless", "error");
    private static final Set<String> REASONS = Set.of("fact", "compliance", "format", "duplicate", "other");
    private static final Map<String, String> LEGACY_RATINGS = Map.of("like", "useful", "dislike", "useless");

    private final TaskFeedbackMapper taskFeedbackMapper;
    private final GenTaskMapper genTaskMapper;

    public TaskFeedbackService(TaskFeedbackMapper taskFeedbackMapper, GenTaskMapper genTaskMapper) {
        this.taskFeedbackMapper = taskFeedbackMapper;
        this.genTaskMapper = genTaskMapper;
    }

    @Transactional(rollbackFor = Exception.class)
    public void submit(Long userId, Long taskId, TaskFeedbackRequest request) {
        if (userId == null) {
            throw new BusinessException(401, "未登录");
        }
        if (taskId == null) {
            throw new BusinessException(400, "任务ID不能为空");
        }
        if (request == null) {
            throw new BusinessException(400, "反馈内容不能为空");
        }
        GenTask task = genTaskMapper.selectById(taskId);
        if (task == null) {
            throw new BusinessException(404, "任务不存在");
        }
        if (!userId.equals(task.getUserId())) {
            throw new BusinessException(403, "无权反馈此任务");
        }
        if ("PENDING".equals(task.getStatus()) || "RUNNING".equals(task.getStatus())) {
            throw new BusinessException(409, "任务仍在执行中，完成后才能反馈");
        }
        String rating = normalizeRating(request.getRating());
        String reason = normalizeReason(request.getReason(), rating);
        String detail = StringUtils.hasText(request.getDetail()) ? request.getDetail().trim() : null;
        if (detail != null && detail.length() > 1000) {
            throw new BusinessException(400, "补充说明不能超过1000字");
        }

        LocalDateTime now = LocalDateTime.now();
        // 用模板ID作为提示词版本的可追溯标识，便于按模板统计问题
        String promptVersion = task.getTemplateId() == null ? null : "template:" + task.getTemplateId();
        TaskFeedback existing = taskFeedbackMapper.selectOne(new LambdaQueryWrapper<TaskFeedback>()
                .eq(TaskFeedback::getUserId, userId)
                .eq(TaskFeedback::getTaskId, taskId)
                .last("LIMIT 1"));
        if (existing == null) {
            TaskFeedback feedback = new TaskFeedback();
            feedback.setUserId(userId);
            feedback.setTaskId(taskId);
            feedback.setRating(rating);
            feedback.setReason(reason);
            feedback.setDetail(detail);
            feedback.setModel(task.getLlmModel());
            feedback.setPromptVersion(promptVersion);
            feedback.setCreatedAt(now);
            feedback.setUpdatedAt(now);
            taskFeedbackMapper.insert(feedback);
        } else {
            // 同一用户对同一任务只保留最新一次反馈，方便用户改判
            existing.setRating(rating);
            existing.setReason(reason);
            existing.setDetail(detail);
            existing.setModel(task.getLlmModel());
            existing.setPromptVersion(promptVersion);
            existing.setUpdatedAt(now);
            taskFeedbackMapper.updateById(existing);
        }
    }

    private String normalizeRating(String raw) {
        if (!StringUtils.hasText(raw)) {
            throw new BusinessException(400, "rating 不能为空");
        }
        String value = raw.trim().toLowerCase();
        value = LEGACY_RATINGS.getOrDefault(value, value);
        if (!RATINGS.contains(value)) {
            throw new BusinessException(400, "rating 仅支持 useful/useless/error");
        }
        return value;
    }

    private String normalizeReason(String raw, String rating) {
        if (!"error".equals(rating)) {
            return null;
        }
        if (!StringUtils.hasText(raw)) {
            return "other";
        }
        String value = raw.trim().toLowerCase();
        if (!REASONS.contains(value)) {
            throw new BusinessException(400, "reason 仅支持 fact/compliance/format/duplicate/other");
        }
        return value;
    }
}
