package com.marketing.generator.controller.admin;

import com.marketing.generator.common.BusinessException;
import com.marketing.generator.common.Result;
import com.marketing.generator.workflow.WorkflowAgentAdminService;
import com.marketing.generator.workflow.WorkflowDtos;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

/**
 * 管理端一站式工作流模板治理。
 */
@Tag(name = "管理端-一站式工作流")
@SecurityRequirement(name = "Bearer JWT")
@RestController
@RequestMapping("/api/admin/workflow-agent/templates")
public class AdminWorkflowAgentController {

    private final WorkflowAgentAdminService adminService;

    public AdminWorkflowAgentController(WorkflowAgentAdminService adminService) {
        this.adminService = adminService;
    }

    @Operation(summary = "模板列表")
    @GetMapping
    public Result<List<WorkflowDtos.AdminTemplateVO>> list() {
        return Result.success(adminService.list());
    }

    @Operation(summary = "模板详情与版本")
    @GetMapping("/{code}")
    public Result<WorkflowDtos.AdminTemplateDetailVO> detail(@PathVariable String code) {
        return Result.success(adminService.detail(code));
    }

    @Operation(summary = "创建模板草稿")
    @PostMapping
    public Result<WorkflowDtos.AdminTemplateDetailVO> create(
            @RequestBody WorkflowDtos.CreateTemplateRequest request) {
        return Result.success(adminService.create(request));
    }

    @Operation(summary = "保存模板草稿")
    @PutMapping("/{code}")
    public Result<WorkflowDtos.AdminTemplateDetailVO> save(
            @PathVariable String code,
            @RequestBody WorkflowDtos.SaveTemplateRequest request) {
        return Result.success(adminService.saveDraft(code, request));
    }

    @Operation(summary = "发布模板版本")
    @PostMapping("/{code}/publish")
    public Result<WorkflowDtos.AdminTemplateDetailVO> publish(
            @PathVariable String code,
            @RequestBody(required = false) Map<String, Object> body) {
        Integer version = null;
        if (body != null && body.get("version") != null) {
            version = Integer.valueOf(String.valueOf(body.get("version")));
        }
        return Result.success(adminService.publish(code, version));
    }

    @Operation(summary = "下线模板")
    @PostMapping("/{code}/offline")
    public Result<WorkflowDtos.AdminTemplateDetailVO> offline(@PathVariable String code) {
        return Result.success(adminService.offline(code));
    }

    @Operation(summary = "回滚到指定版本")
    @PostMapping("/{code}/rollback")
    public Result<WorkflowDtos.AdminTemplateDetailVO> rollback(
            @PathVariable String code,
            @RequestBody Map<String, Object> body) {
        Object version = body == null ? null : body.get("version");
        if (version == null) {
            throw new BusinessException(400, "请指定回滚版本");
        }
        return Result.success(adminService.rollback(code, Integer.parseInt(String.valueOf(version))));
    }

    @Operation(summary = "更新灰度与排序")
    @PutMapping("/{code}/gray")
    public Result<WorkflowDtos.AdminTemplateDetailVO> gray(
            @PathVariable String code,
            @RequestBody WorkflowDtos.GrayRequest request) {
        return Result.success(adminService.updateGray(code, request));
    }

    @Operation(summary = "模板熔断开关")
    @PutMapping("/{code}/enabled")
    public Result<WorkflowDtos.AdminTemplateDetailVO> enabled(
            @PathVariable String code,
            @RequestBody WorkflowDtos.EnabledRequest request) {
        return Result.success(adminService.toggleEnabled(code, Boolean.TRUE.equals(request.getEnabled())));
    }

    @Operation(summary = "模板运行监控")
    @GetMapping("/{code}/stats")
    public Result<WorkflowDtos.AdminStatsVO> stats(@PathVariable String code) {
        return Result.success(adminService.stats(code));
    }
}
