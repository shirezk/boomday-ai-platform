package com.marketing.generator.service;

import cn.hutool.json.JSONUtil;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.marketing.generator.common.BusinessException;
import com.marketing.generator.dto.GenerateRequest;
import com.marketing.generator.dto.GenerateResult;
import com.marketing.generator.entity.GenTask;
import com.marketing.generator.entity.WorkflowTemplate;
import com.marketing.generator.mapper.GenTaskMapper;
import com.marketing.generator.mapper.WorkflowTemplateMapper;
import com.marketing.generator.workflow.WorkflowDtos;
import com.marketing.generator.workflow.WorkflowRunService;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 用户工作流模板：从历史任务保存生成参数，并支持一键复用。
 */
@Service
public class WorkflowTemplateService {

    private final WorkflowTemplateMapper workflowTemplateMapper;
    private final GenTaskMapper genTaskMapper;
    private final GenerateFacade generateFacade;
    private final WorkflowRunService workflowRunService;

    public WorkflowTemplateService(WorkflowTemplateMapper workflowTemplateMapper,
                                   GenTaskMapper genTaskMapper,
                                   GenerateFacade generateFacade,
                                   WorkflowRunService workflowRunService) {
        this.workflowTemplateMapper = workflowTemplateMapper;
        this.genTaskMapper = genTaskMapper;
        this.generateFacade = generateFacade;
        this.workflowRunService = workflowRunService;
    }

    public List<WorkflowTemplate> list(Long userId) {
        if (userId == null) {
            throw new BusinessException(401, "未登录");
        }
        return workflowTemplateMapper.selectList(new LambdaQueryWrapper<WorkflowTemplate>()
                .eq(WorkflowTemplate::getUserId, userId)
                .eq(WorkflowTemplate::getStatus, 1)
                .orderByDesc(WorkflowTemplate::getCreatedAt));
    }

    /**
     * 从历史任务保存工作流：优先复制任务原始生成请求，缺失时按任务字段拼装。
     */
    public WorkflowTemplate saveFromTask(Long userId, Long taskId, String name, String description) {
        if (userId == null) {
            throw new BusinessException(401, "未登录");
        }
        GenTask task = taskId == null ? null : genTaskMapper.selectById(taskId);
        if (task == null || !userId.equals(task.getUserId())) {
            throw new BusinessException(404, "任务不存在或无权访问");
        }
        WorkflowTemplate template = new WorkflowTemplate();
        template.setUserId(userId);
        template.setWorkspaceId(task.getWorkspaceId());
        template.setName(StringUtils.hasText(name) ? name.trim() : defaultName(task));
        template.setDescription(description);
        template.setModule(defaultIfBlank(task.getModule(), "marketing"));
        template.setTaskType(defaultIfBlank(task.getTaskType(), "content_generate"));
        template.setPlatform(task.getPlatform());
        template.setBrandId(task.getBrandId());
        template.setSourceTaskId(task.getId());
        template.setParamsJson(resolveParams(task));
        template.setStatus(1);
        template.setCreatedAt(LocalDateTime.now());
        template.setUpdatedAt(LocalDateTime.now());
        workflowTemplateMapper.insert(template);
        return template;
    }

    public void delete(Long userId, Long id) {
        if (userId == null) {
            throw new BusinessException(401, "未登录");
        }
        WorkflowTemplate template = requireOwned(userId, id);
        workflowTemplateMapper.deleteById(template.getId());
    }

    /**
     * 复用工作流：解析参数后走统一生成管线（会重新计费），不设置 retryOfTaskId。
     */
    public GenerateResult run(Long userId, Long id) {
        if (userId == null) {
            throw new BusinessException(401, "未登录");
        }
        WorkflowTemplate template = requireOwned(userId, id);
        if (!StringUtils.hasText(template.getParamsJson())) {
            throw new BusinessException(400, "工作流参数为空，无法运行");
        }
        if ("workflow_agent".equals(template.getModule())) {
            return runWorkflowAgent(userId, template);
        }
        GenerateRequest request;
        try {
            request = JSONUtil.toBean(template.getParamsJson(), GenerateRequest.class);
        } catch (Exception e) {
            throw new BusinessException(400, "工作流参数解析失败");
        }
        request.setRetryOfTaskId(null);
        return generateFacade.generate(request, userId);
    }

    /**
     * 运行“另存为我的工作流”保存的一站式工作流：重新报价、扣费并创建新运行。
     */
    private GenerateResult runWorkflowAgent(Long userId, WorkflowTemplate template) {
        try {
            cn.hutool.json.JSONObject json = JSONUtil.parseObj(template.getParamsJson());
            String workflowCode = json.getStr("workflowCode");
            if (!StringUtils.hasText(workflowCode)) {
                throw new BusinessException(400, "工作流缺少模板编码");
            }
            WorkflowDtos.CreateRunRequest request = new WorkflowDtos.CreateRunRequest();
            request.setWorkflowCode(workflowCode);
            request.setInput(json.getJSONObject("input") == null
                    ? java.util.Map.of() : json.getJSONObject("input"));
            request.setOptions(json.getJSONObject("options") == null
                    ? java.util.Map.of() : json.getJSONObject("options"));
            WorkflowDtos.CreateRunVO run = workflowRunService.createRun(userId, request);
            GenerateResult result = new GenerateResult();
            result.setTaskId(String.valueOf(run.getRunId()));
            result.setMessage("已创建一键工作流运行");
            return result;
        } catch (BusinessException e) {
            throw e;
        } catch (Exception e) {
            throw new BusinessException(400, "工作流参数解析失败");
        }
    }

    private WorkflowTemplate requireOwned(Long userId, Long id) {
        WorkflowTemplate template = id == null ? null : workflowTemplateMapper.selectById(id);
        if (template == null || !userId.equals(template.getUserId())
                || !Integer.valueOf(1).equals(template.getStatus())) {
            throw new BusinessException(404, "工作流不存在或无权访问");
        }
        return template;
    }

    private String resolveParams(GenTask task) {
        if (StringUtils.hasText(task.getRequestJson())) {
            return task.getRequestJson();
        }
        GenerateRequest request = new GenerateRequest();
        request.setModule(defaultIfBlank(task.getModule(), "marketing"));
        request.setTaskType(defaultIfBlank(task.getTaskType(), "content_generate"));
        request.setPlatform(task.getPlatform());
        request.setBrand(task.getBrand());
        request.setBrandId(task.getBrandId());
        request.setTemplateId(task.getTemplateId());
        request.setHotTopic(task.getHotTopic());
        request.setVideoModel(task.getVideoModel());
        request.setWithImage(task.getWithImage() != null && task.getWithImage() == 1);
        request.setLlmModel(task.getLlmModel());
        request.setUserPrompt(task.getUserPrompt());
        request.setImagePrompt(task.getImagePrompt());
        return JSONUtil.toJsonStr(request);
    }

    private String defaultName(GenTask task) {
        if (StringUtils.hasText(task.getBrand())) {
            return task.getBrand() + "工作流";
        }
        if (StringUtils.hasText(task.getPlatform())) {
            return task.getPlatform() + "工作流";
        }
        return "未命名工作流";
    }

    private String defaultIfBlank(String value, String fallback) {
        return StringUtils.hasText(value) ? value : fallback;
    }
}
