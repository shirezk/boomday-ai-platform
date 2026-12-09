package com.marketing.generator.controller.user;

import com.marketing.generator.common.Result;
import com.marketing.generator.common.SecurityUtil;
import com.marketing.generator.dto.GenerateResult;
import com.marketing.generator.entity.WorkflowTemplate;
import com.marketing.generator.service.WorkflowTemplateService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

/**
 * C 端用户工作流模板。
 */
@Tag(name = "工作流模板")
@SecurityRequirement(name = "Bearer JWT")
@RestController
@RequestMapping("/api/user/workflows")
public class WorkflowTemplateController {

    private final WorkflowTemplateService workflowTemplateService;

    public WorkflowTemplateController(WorkflowTemplateService workflowTemplateService) {
        this.workflowTemplateService = workflowTemplateService;
    }

    @Operation(summary = "工作流列表")
    @GetMapping
    public Result<List<WorkflowTemplate>> list() {
        return Result.success(workflowTemplateService.list(SecurityUtil.currentUserId()));
    }

    @Operation(summary = "从任务保存工作流")
    @PostMapping("/from-task/{taskId}")
    public Result<WorkflowTemplate> saveFromTask(
            @Parameter(description = "来源任务ID") @PathVariable Long taskId,
            @RequestBody(required = false) Map<String, String> body) {
        String name = body == null ? null : body.get("name");
        String description = body == null ? null : body.get("description");
        return Result.success(workflowTemplateService.saveFromTask(
                SecurityUtil.currentUserId(), taskId, name, description));
    }

    @Operation(summary = "删除工作流")
    @DeleteMapping("/{id}")
    public Result<Void> delete(@Parameter(description = "工作流ID") @PathVariable Long id) {
        workflowTemplateService.delete(SecurityUtil.currentUserId(), id);
        return Result.success();
    }

    @Operation(summary = "运行工作流", description = "复用保存的生成参数重新生成，会重新扣费")
    @PostMapping("/{id}/run")
    public Result<GenerateResult> run(@Parameter(description = "工作流ID") @PathVariable Long id) {
        return Result.success(workflowTemplateService.run(SecurityUtil.currentUserId(), id));
    }
}
