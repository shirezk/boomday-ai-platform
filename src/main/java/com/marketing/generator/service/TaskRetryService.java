package com.marketing.generator.service;

import cn.hutool.json.JSONUtil;
import com.marketing.generator.common.BusinessException;
import com.marketing.generator.dto.GenerateRequest;
import com.marketing.generator.dto.GenerateResult;
import com.marketing.generator.entity.GenTask;
import com.marketing.generator.mapper.GenTaskMapper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

/**
 * 任务重跑：优先使用任务创建时保存的请求快照，旧任务则按字段尽可能还原。
 */
@Slf4j
@Service
public class TaskRetryService {

    private final GenTaskMapper genTaskMapper;
    private final GenerateFacade generateFacade;

    public TaskRetryService(GenTaskMapper genTaskMapper, GenerateFacade generateFacade) {
        this.genTaskMapper = genTaskMapper;
        this.generateFacade = generateFacade;
    }

    /**
     * 以原任务参数重新发起一次生成，会重新校验权限与余额并产生新的扣费。
     */
    public GenerateResult retry(Long userId, Long taskId) {
        if (userId == null) {
            throw new BusinessException(401, "未登录");
        }
        GenTask task = genTaskMapper.selectById(taskId);
        if (task == null) {
            throw new BusinessException(404, "任务不存在");
        }
        if (!userId.equals(task.getUserId())) {
            throw new BusinessException(403, "无权重跑他人任务");
        }
        if ("PENDING".equals(task.getStatus()) || "RUNNING".equals(task.getStatus())) {
            throw new BusinessException(409, "任务仍在执行中，请等待结束或先取消");
        }
        GenerateRequest req = parseRequest(task);
        req.setRetryOfTaskId(taskId);
        req.setPlatforms(null);
        return generateFacade.generate(req, userId);
    }

    private GenerateRequest parseRequest(GenTask task) {
        if (StringUtils.hasText(task.getRequestJson())) {
            try {
                GenerateRequest req = JSONUtil.toBean(task.getRequestJson(), GenerateRequest.class);
                if (req != null) {
                    return req;
                }
            } catch (Exception e) {
                log.warn("任务请求快照解析失败，回退字段还原 taskId={}: {}", task.getId(), e.getMessage());
            }
        }
        GenerateRequest req = new GenerateRequest();
        req.setModule(task.getModule());
        req.setTaskType(task.getTaskType());
        req.setPlatform(task.getPlatform());
        req.setBrand(StringUtils.hasText(task.getBrand()) ? task.getBrand() : "未命名品牌");
        req.setBrandId(task.getBrandId());
        req.setTemplateId(task.getTemplateId());
        req.setHotTopic(task.getHotTopic());
        req.setVideoModel(task.getVideoModel());
        req.setWithImage(Integer.valueOf(1).equals(task.getWithImage()));
        req.setLlmModel(task.getLlmModel());
        req.setUserPrompt(task.getUserPrompt());
        req.setImagePrompt(task.getImagePrompt());
        return req;
    }
}
