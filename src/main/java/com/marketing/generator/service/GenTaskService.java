package com.marketing.generator.service;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.marketing.generator.dto.GenerateRequest;
import com.marketing.generator.dto.GenerateResult;
import com.marketing.generator.dto.TaskPageQuery;
import com.marketing.generator.dto.TaskVO;

import java.util.List;

public interface GenTaskService {

    Long createTask(Long userId, GenerateRequest req);

    Long createTask(Long userId, String module, String taskType, String featureCode, String description);

    /**
     * 带平台与任务名称的创建：用于没有品牌上下文的功能页，
     * 保证任务历史能展示「平台 + 名称」而不是「未命名任务」。
     */
    Long createTask(Long userId, String module, String taskType, String featureCode,
                    String description, String platform, String brand);

    Long createSubTask(Long userId, String module, String taskType, String platform,
                       Long parentTaskId, String description, String thirdPartyTaskId);

    Long createSubTask(Long userId, String module, String taskType, String platform,
                       Long parentTaskId, String description, String thirdPartyTaskId, String videoModel);

    void markSuccess(Long taskId, GenerateResult result);

    void markFailed(Long taskId, String errorMsg);

    Page<TaskVO> pageUserTasks(Long userId, TaskPageQuery query);

    TaskVO getUserTask(Long userId, Long taskId);

    Page<TaskVO> pageAllTasks(TaskPageQuery query);

    /**
     * 按筛选条件查询导出用任务列表（最多 limit 条）。
     */
    List<com.marketing.generator.entity.GenTask> listForExport(TaskPageQuery query, int limit);

    TaskVO getTaskDetail(Long taskId);

    List<TaskVO> listSubTasks(Long parentTaskId);
}
