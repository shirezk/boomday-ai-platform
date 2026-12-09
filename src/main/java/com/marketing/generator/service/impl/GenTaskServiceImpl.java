package com.marketing.generator.service.impl;

import cn.hutool.json.JSONUtil;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.marketing.generator.common.BusinessException;
import com.marketing.generator.common.TaskLabelUtil;
import com.marketing.generator.dto.GenerateRequest;
import com.marketing.generator.dto.GenerateResult;
import com.marketing.generator.dto.TaskPageQuery;
import com.marketing.generator.dto.TaskVO;
import com.marketing.generator.entity.BrandProfile;
import com.marketing.generator.entity.GenTask;
import com.marketing.generator.entity.GenTaskResult;
import com.marketing.generator.entity.SysPointsLog;
import com.marketing.generator.mapper.GenTaskMapper;
import com.marketing.generator.mapper.GenTaskResultMapper;
import com.marketing.generator.mapper.SysPointsLogMapper;
import com.marketing.generator.service.BrandService;
import com.marketing.generator.service.GenTaskService;
import com.marketing.generator.service.MediaAssetService;
import com.marketing.generator.service.NotificationService;
import com.marketing.generator.service.WorkspaceService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@Slf4j
@Service
public class GenTaskServiceImpl implements GenTaskService {

    private final GenTaskMapper genTaskMapper;
    private final GenTaskResultMapper genTaskResultMapper;
    private final SysPointsLogMapper sysPointsLogMapper;
    private final BrandService brandService;
    private final WorkspaceService workspaceService;
    private final NotificationService notificationService;
    private final MediaAssetService mediaAssetService;

    public GenTaskServiceImpl(GenTaskMapper genTaskMapper,
                              GenTaskResultMapper genTaskResultMapper,
                              SysPointsLogMapper sysPointsLogMapper,
                              BrandService brandService,
                              WorkspaceService workspaceService,
                              NotificationService notificationService,
                              MediaAssetService mediaAssetService) {
        this.genTaskMapper = genTaskMapper;
        this.genTaskResultMapper = genTaskResultMapper;
        this.sysPointsLogMapper = sysPointsLogMapper;
        this.brandService = brandService;
        this.workspaceService = workspaceService;
        this.notificationService = notificationService;
        this.mediaAssetService = mediaAssetService;
    }

    @Override
    public Long createTask(Long userId, GenerateRequest req) {
        GenTask task = new GenTask();
        task.setUserId(userId);
        task.setWorkspaceId(workspaceService.defaultWorkspaceId(userId));
        task.setModule(req.getModule() != null ? req.getModule() : "marketing");
        task.setTaskType(req.getTaskType() != null ? req.getTaskType() : "content_generate");
        task.setPlatform(req.getPlatform());
        task.setBrand(req.getBrand());
        task.setBrandId(req.getBrandId());
        task.setTemplateId(req.getTemplateId());
        BrandProfile brandProfile = brandService.findOwned(req.getBrandId(), userId);
        if (brandProfile != null) {
            task.setBrandId(brandProfile.getId());
            task.setBrand(brandProfile.getName());
            task.setBrandSnapshot(brandService.snapshot(brandProfile));
        } else if (StringUtils.hasText(req.getBrand())) {
            Map<String, Object> snapshot = new java.util.LinkedHashMap<>();
            snapshot.put("name", req.getBrand());
            task.setBrandSnapshot(JSONUtil.toJsonStr(snapshot));
        }
        task.setHotTopic(req.getHotTopic());
        task.setVideoModel(req.getVideoModel());
        task.setWithImage(Boolean.TRUE.equals(req.getWithImage()) ? 1 : 0);
        task.setLlmModel(req.getLlmModel());
        task.setUserPrompt(req.getUserPrompt());
        task.setImagePrompt(req.getImagePrompt());
        task.setRetryOfTaskId(req.getRetryOfTaskId());
        task.setRequestJson(JSONUtil.toJsonStr(req));
        task.setStatus("RUNNING");
        task.setCreateTime(LocalDateTime.now());
        genTaskMapper.insert(task);
        return task.getId();
    }

    @Override
    public Long createTask(Long userId, String module, String taskType, String featureCode, String description) {
        return createTask(userId, module, taskType, featureCode, description, "", null);
    }

    @Override
    public Long createTask(Long userId, String module, String taskType, String featureCode,
                           String description, String platform, String brand) {
        GenTask task = new GenTask();
        task.setUserId(userId);
        task.setWorkspaceId(workspaceService.defaultWorkspaceId(userId));
        task.setModule(module);
        task.setTaskType(taskType);
        task.setPlatform(platform != null ? platform : "");
        task.setBrand(brand);
        task.setUserPrompt(description);
        task.setStatus("RUNNING");
        task.setCreateTime(LocalDateTime.now());
        genTaskMapper.insert(task);
        return task.getId();
    }

    @Override
    public Long createSubTask(Long userId, String module, String taskType, String platform,
                              Long parentTaskId, String description, String thirdPartyTaskId) {
        return createSubTask(userId, module, taskType, platform, parentTaskId, description, thirdPartyTaskId, null);
    }

    @Override
    public Long createSubTask(Long userId, String module, String taskType, String platform,
                              Long parentTaskId, String description, String thirdPartyTaskId, String videoModel) {
        GenTask task = new GenTask();
        task.setUserId(userId);
        task.setWorkspaceId(workspaceService.defaultWorkspaceId(userId));
        task.setModule(module);
        task.setTaskType(taskType);
        task.setPlatform(platform != null ? platform : "");
        task.setParentTaskId(parentTaskId);
        task.setThirdPartyTaskId(thirdPartyTaskId);
        task.setUserPrompt(description);
        task.setVideoModel(videoModel);
        task.setStatus("RUNNING");
        task.setCreateTime(LocalDateTime.now());
        genTaskMapper.insert(task);
        return task.getId();
    }

    @Override
    public void markSuccess(Long taskId, GenerateResult result) {
        GenTask task = genTaskMapper.selectById(taskId);
        if (task == null) {
            throw new BusinessException(404, "任务不存在");
        }
        boolean alreadySuccess = "SUCCESS".equals(task.getStatus());
        LocalDateTime now = LocalDateTime.now();
        GenTask update = new GenTask();
        update.setId(taskId);
        update.setStatus("SUCCESS");
        update.setFinishTime(now);
        if (task.getCreateTime() != null) {
            update.setDurationMs(Duration.between(task.getCreateTime(), now).toMillis());
        }
        genTaskMapper.updateById(update);
        if (!alreadySuccess) {
            notifyTaskResult(task, true, null);
        }

        if (result != null && result.getFullPrompt() != null && !result.getFullPrompt().isBlank()) {
            GenTask promptUpdate = new GenTask();
            promptUpdate.setId(taskId);
            promptUpdate.setFullPrompt(result.getFullPrompt());
            genTaskMapper.updateById(promptUpdate);
        }

        if (result == null) {
            return;
        }
        List<GenTaskResult> savedResults = new ArrayList<>();
        if (StringUtils.hasText(result.getContent())) {
            GenTaskResult textResult = new GenTaskResult();
            textResult.setTaskId(taskId);
            textResult.setResultType("text");
            textResult.setContent(result.getContent());
            genTaskResultMapper.insert(textResult);
            savedResults.add(textResult);
        }
        if (result.getImageUrls() != null && !result.getImageUrls().isEmpty()) {
            GenTaskResult imageResult = new GenTaskResult();
            imageResult.setTaskId(taskId);
            imageResult.setResultType("image");
            imageResult.setImageUrls(JSONUtil.toJsonStr(result.getImageUrls()));
            genTaskResultMapper.insert(imageResult);
            savedResults.add(imageResult);
        }
        if (StringUtils.hasText(result.getVideoUrl())) {
            GenTaskResult videoResult = new GenTaskResult();
            videoResult.setTaskId(taskId);
            videoResult.setResultType("video");
            videoResult.setVideoUrl(result.getVideoUrl());
            videoResult.setCoverUrl(result.getCoverUrl());
            genTaskResultMapper.insert(videoResult);
            savedResults.add(videoResult);
        }
        if (StringUtils.hasText(result.getAudioUrl())) {
            GenTaskResult audioResult = new GenTaskResult();
            audioResult.setTaskId(taskId);
            audioResult.setResultType("audio");
            audioResult.setAudioUrl(result.getAudioUrl());
            genTaskResultMapper.insert(audioResult);
            savedResults.add(audioResult);
        }
        // P1 资产中心：将生成产物登记到媒体资产（失败仅记录日志，不影响任务成功）
        try {
            mediaAssetService.registerTaskOutputs(task.getUserId(), task.getWorkspaceId(), taskId, savedResults);
        } catch (Exception e) {
            log.warn("登记生成任务产物失败, taskId={}: {}", taskId, e.getMessage());
        }
    }

    @Override
    public void markFailed(Long taskId, String errorMsg) {
        GenTask task = genTaskMapper.selectById(taskId);
        boolean alreadyFailed = task != null && "FAILED".equals(task.getStatus());
        GenTask update = new GenTask();
        update.setId(taskId);
        update.setStatus("FAILED");
        update.setFinishTime(LocalDateTime.now());
        update.setErrorMsg(errorMsg);
        genTaskMapper.updateById(update);
        if (!alreadyFailed) {
            notifyTaskResult(task, false, errorMsg);
        }
    }

    /**
     * 任务终态写入站内通知；子任务不单独通知，避免一次生成产生多条消息。
     */
    private void notifyTaskResult(GenTask task, boolean success, String errorMsg) {
        if (task == null || task.getUserId() == null || task.getParentTaskId() != null) {
            return;
        }
        try {
            String title = TaskLabelUtil.title(task, success);
            String content = success
                    ? "任务已处理完成，可前往任务历史查看结果。"
                    : "任务处理失败：" + (StringUtils.hasText(errorMsg) ? errorMsg : "未知错误");
            notificationService.notifyWithBiz(task.getUserId(), "task", title, content,
                    "task", task.getId(), false);
        } catch (Exception e) {
            log.warn("写入任务通知失败, taskId={}: {}", task.getId(), e.getMessage());
        }
    }

    @Override
    public Page<TaskVO> pageUserTasks(Long userId, TaskPageQuery query) {
        Page<GenTask> taskPage = new Page<>(resolveCurrent(query), resolveSize(query));
        LambdaQueryWrapper<GenTask> wrapper = new LambdaQueryWrapper<>();
        wrapper.eq(GenTask::getUserId, userId);
        applyFilters(wrapper, query);
        wrapper.orderByDesc(GenTask::getId);
        genTaskMapper.selectPage(taskPage, wrapper);
        return toVoPage(taskPage, !Boolean.FALSE.equals(query.getIncludeResults()));
    }

    @Override
    public TaskVO getUserTask(Long userId, Long taskId) {
        GenTask task = requireTask(taskId);
        if (!task.getUserId().equals(userId)) {
            throw new BusinessException(403, "无权限访问该任务");
        }
        return TaskVO.from(task, listResults(taskId), null);
    }

    @Override
    public Page<TaskVO> pageAllTasks(TaskPageQuery query) {
        Page<GenTask> taskPage = new Page<>(resolveCurrent(query), resolveSize(query));
        LambdaQueryWrapper<GenTask> wrapper = new LambdaQueryWrapper<>();
        applyFilters(wrapper, query);
        wrapper.orderByDesc(GenTask::getId);
        genTaskMapper.selectPage(taskPage, wrapper);
        return toVoPage(taskPage, !Boolean.FALSE.equals(query.getIncludeResults()));
    }

    @Override
    public List<GenTask> listForExport(TaskPageQuery query, int limit) {
        int max = limit > 0 ? limit : 10000;
        LambdaQueryWrapper<GenTask> wrapper = new LambdaQueryWrapper<>();
        applyFilters(wrapper, query);
        wrapper.orderByDesc(GenTask::getId).last("LIMIT " + max);
        return genTaskMapper.selectList(wrapper);
    }

    @Override
    public TaskVO getTaskDetail(Long taskId) {
        GenTask task = requireTask(taskId);
        List<GenTaskResult> results = listResults(taskId);
        List<SysPointsLog> pointsLogs = listPointsLogs(taskId);
        TaskVO vo = TaskVO.from(task, results, pointsLogs);
        vo.setSubTasks(listSubTasks(taskId));
        return vo;
    }

    @Override
    public List<TaskVO> listSubTasks(Long parentTaskId) {
        if (parentTaskId == null) {
            return Collections.emptyList();
        }
        List<GenTask> tasks = genTaskMapper.selectList(new LambdaQueryWrapper<GenTask>()
                .eq(GenTask::getParentTaskId, parentTaskId)
                .orderByAsc(GenTask::getId));
        if (tasks == null || tasks.isEmpty()) {
            return Collections.emptyList();
        }
        List<Long> taskIds = tasks.stream().map(GenTask::getId).collect(Collectors.toList());
        List<GenTaskResult> results = genTaskResultMapper.selectList(new LambdaQueryWrapper<GenTaskResult>()
                .in(GenTaskResult::getTaskId, taskIds)
                .orderByAsc(GenTaskResult::getId));
        Map<Long, List<GenTaskResult>> resultMap = results.stream()
                .collect(Collectors.groupingBy(GenTaskResult::getTaskId));
        return tasks.stream()
                .map(t -> TaskVO.from(t, resultMap.getOrDefault(t.getId(), Collections.emptyList())))
                .collect(Collectors.toList());
    }

    private GenTask requireTask(Long taskId) {
        GenTask task = genTaskMapper.selectById(taskId);
        if (task == null) {
            throw new BusinessException(404, "任务不存在");
        }
        return task;
    }

    private List<GenTaskResult> listResults(Long taskId) {
        return genTaskResultMapper.selectList(new LambdaQueryWrapper<GenTaskResult>()
                .eq(GenTaskResult::getTaskId, taskId)
                .orderByAsc(GenTaskResult::getId));
    }

    private List<SysPointsLog> listPointsLogs(Long taskId) {
        return sysPointsLogMapper.selectList(new LambdaQueryWrapper<SysPointsLog>()
                .eq(SysPointsLog::getRefTaskId, taskId)
                .orderByAsc(SysPointsLog::getId));
    }

    private void applyFilters(LambdaQueryWrapper<GenTask> wrapper, TaskPageQuery query) {
        if (StringUtils.hasText(query.getModule())) {
            wrapper.eq(GenTask::getModule, query.getModule());
        }
        if (StringUtils.hasText(query.getTaskType())) {
            wrapper.eq(GenTask::getTaskType, query.getTaskType());
        }
        if (query.getParentTaskId() != null) {
            wrapper.eq(GenTask::getParentTaskId, query.getParentTaskId());
        }
        if (StringUtils.hasText(query.getPlatform())) {
            wrapper.eq(GenTask::getPlatform, query.getPlatform());
        }
        if (StringUtils.hasText(query.getStatus())) {
            wrapper.eq(GenTask::getStatus, query.getStatus());
        }
        if (StringUtils.hasText(query.getStartDate())) {
            LocalDate start = LocalDate.parse(query.getStartDate());
            wrapper.ge(GenTask::getCreateTime, start.atStartOfDay());
        }
        if (StringUtils.hasText(query.getEndDate())) {
            LocalDate end = LocalDate.parse(query.getEndDate());
            wrapper.le(GenTask::getCreateTime, end.atTime(23, 59, 59));
        }
        if (query.getUserId() != null) {
            wrapper.eq(GenTask::getUserId, query.getUserId());
        }
        if (StringUtils.hasText(query.getBrand())) {
            wrapper.like(GenTask::getBrand, query.getBrand());
        }
        if (StringUtils.hasText(query.getLlmModel())) {
            wrapper.eq(GenTask::getLlmModel, query.getLlmModel());
        }
    }

    private Page<TaskVO> toVoPage(Page<GenTask> taskPage, boolean includeResults) {
        Page<TaskVO> result = new Page<>(taskPage.getCurrent(), taskPage.getSize(), taskPage.getTotal());
        List<GenTask> tasks = taskPage.getRecords();
        if (tasks == null || tasks.isEmpty()) {
            result.setRecords(Collections.emptyList());
            return result;
        }
        if (!includeResults) {
            result.setRecords(tasks.stream()
                    .map(task -> TaskVO.from(task, Collections.emptyList()))
                    .collect(Collectors.toList()));
            return result;
        }
        List<Long> taskIds = tasks.stream().map(GenTask::getId).collect(Collectors.toList());
        List<GenTaskResult> results = genTaskResultMapper.selectList(new LambdaQueryWrapper<GenTaskResult>()
                .in(GenTaskResult::getTaskId, taskIds)
                .orderByAsc(GenTaskResult::getId));
        Map<Long, List<GenTaskResult>> resultMap = results.stream()
                .collect(Collectors.groupingBy(GenTaskResult::getTaskId));
        result.setRecords(tasks.stream()
                .map(task -> TaskVO.from(task, resultMap.getOrDefault(task.getId(), Collections.emptyList())))
                .collect(Collectors.toList()));
        return result;
    }

    private long resolveCurrent(TaskPageQuery query) {
        return query.getCurrent() == null ? 1L : query.getCurrent();
    }

    private long resolveSize(TaskPageQuery query) {
        return query.getSize() == null ? 10L : query.getSize();
    }
}
