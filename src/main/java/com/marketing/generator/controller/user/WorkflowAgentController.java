package com.marketing.generator.controller.user;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.marketing.generator.common.BusinessException;
import com.marketing.generator.common.Result;
import com.marketing.generator.common.SecurityUtil;
import com.marketing.generator.security.RateLimit;
import com.marketing.generator.workflow.WorkflowDefinition;
import com.marketing.generator.workflow.WorkflowDtos;
import com.marketing.generator.workflow.WorkflowEventService;
import com.marketing.generator.workflow.WorkflowRunService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.util.List;
import java.util.Map;

/**
 * 一站式工作流生成 Agent 用户端接口。
 */
@Tag(name = "一站式工作流")
@SecurityRequirement(name = "Bearer JWT")
@RestController
@RequestMapping("/api/workflows/agent")
public class WorkflowAgentController {

    private final WorkflowRunService runService;
    private final WorkflowEventService eventService;

    public WorkflowAgentController(WorkflowRunService runService,
                                   WorkflowEventService eventService) {
        this.runService = runService;
        this.eventService = eventService;
    }

    @Operation(summary = "工作流目录")
    @GetMapping("/catalog")
    public Result<List<WorkflowDtos.CatalogItem>> catalog() {
        return Result.success(runService.catalog(SecurityUtil.currentUserId()));
    }

    @Operation(summary = "工作流详情")
    @GetMapping("/catalog/{code}")
    public Result<WorkflowDefinition> detail(@PathVariable String code) {
        return Result.success(runService.detail(code, SecurityUtil.currentUserId()));
    }

    @Operation(summary = "工作流报价")
    @PostMapping("/quote")
    public Result<WorkflowDtos.QuoteVO> quote(@RequestBody WorkflowDtos.QuoteRequest request) {
        return Result.success(runService.quote(requireUserId(), request));
    }

    @Operation(summary = "创建运行")
    @RateLimit(name = "workflow-run-create", limit = 10, windowSeconds = 60)
    @PostMapping("/runs")
    public Result<WorkflowDtos.CreateRunVO> createRun(@RequestBody WorkflowDtos.CreateRunRequest request) {
        return Result.success(runService.createRun(requireUserId(), request));
    }

    @Operation(summary = "运行列表")
    @GetMapping("/runs")
    public Result<Page<WorkflowDtos.RunVO>> list(@RequestParam(defaultValue = "1") int page,
                                                 @RequestParam(defaultValue = "10") int size,
                                                 @RequestParam(required = false) String status,
                                                 @RequestParam(required = false) String workflowCode,
                                                 @RequestParam(required = false) String keyword,
                                                 @RequestParam(required = false) String startDate,
                                                 @RequestParam(required = false) String endDate) {
        return Result.success(runService.list(requireUserId(), page, size,
                status, workflowCode, keyword, startDate, endDate));
    }

    @Operation(summary = "最近一次同模板输入")
    @GetMapping("/runs/latest-input")
    public Result<Map<String, Object>> latestInput(@RequestParam String workflowCode) {
        return Result.success(runService.latestInput(requireUserId(), workflowCode));
    }

    @Operation(summary = "运行详情")
    @GetMapping("/runs/{runId}")
    public Result<WorkflowDtos.RunVO> runDetail(@PathVariable Long runId) {
        return Result.success(runService.detail(runId, requireUserId()));
    }

    @Operation(summary = "运行输入快照（再来一版）")
    @GetMapping("/runs/{runId}/input")
    public Result<Map<String, Object>> runInput(@PathVariable Long runId) {
        return Result.success(runService.runInput(runId, requireUserId()));
    }

    @Operation(summary = "订阅运行事件")
    @GetMapping(value = "/runs/{runId}/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public SseEmitter stream(@PathVariable Long runId,
                             @RequestHeader(value = "Last-Event-ID", required = false) Long lastEventId,
                             HttpServletResponse response) {
        Long userId = requireUserId();
        runService.detail(runId, userId);
        response.setHeader("Cache-Control", "no-cache");
        response.setHeader("X-Accel-Buffering", "no");
        return eventService.subscribe(runId, lastEventId);
    }

    @Operation(summary = "执行动作")
    @PostMapping("/runs/{runId}/actions")
    public Result<Void> action(@PathVariable Long runId,
                               @RequestBody WorkflowDtos.ActionRequest request) {
        runService.action(runId, requireUserId(), request);
        return Result.success();
    }

    @Operation(summary = "重新生成单个产物")
    @PostMapping("/runs/{runId}/artifacts/{artifactId}/regenerate")
    public Result<WorkflowDtos.ArtifactVO> regenerate(@PathVariable Long runId,
                                                      @PathVariable Long artifactId) {
        return Result.success(runService.regenerateArtifact(runId, artifactId, requireUserId()));
    }

    @Operation(summary = "编辑文本产物并生成新版本")
    @PutMapping("/runs/{runId}/artifacts/{artifactId}")
    public Result<WorkflowDtos.ArtifactVO> updateArtifact(
            @PathVariable Long runId,
            @PathVariable Long artifactId,
            @RequestBody(required = false) Map<String, Object> body) {
        Object content = body == null ? null : body.get("content");
        return Result.success(runService.updateArtifactContent(runId, artifactId,
                requireUserId(), content == null ? null : String.valueOf(content)));
    }

    @Operation(summary = "产物版本列表")
    @GetMapping("/runs/{runId}/artifacts/{artifactId}/versions")
    public Result<List<WorkflowDtos.ArtifactVO>> versions(@PathVariable Long runId,
                                                          @PathVariable Long artifactId) {
        return Result.success(runService.artifactVersions(runId, artifactId, requireUserId()));
    }

    @Operation(summary = "回滚到指定产物版本")
    @PostMapping("/runs/{runId}/artifacts/{artifactId}/versions/{versionId}/restore")
    public Result<WorkflowDtos.ArtifactVO> restoreVersion(@PathVariable Long runId,
                                                          @PathVariable Long artifactId,
                                                          @PathVariable Long versionId) {
        return Result.success(runService.restoreArtifactVersion(runId, artifactId,
                versionId, requireUserId()));
    }

    @Operation(summary = "收藏产物到资产中心")
    @PostMapping("/runs/{runId}/artifacts/{artifactId}/favorite")
    public Result<Void> favorite(@PathVariable Long runId, @PathVariable Long artifactId) {
        runService.favoriteArtifact(runId, artifactId, requireUserId());
        return Result.success();
    }

    @Operation(summary = "设置封面")
    @PostMapping("/runs/{runId}/artifacts/{artifactId}/cover")
    public Result<Void> setCover(@PathVariable Long runId, @PathVariable Long artifactId) {
        runService.setArtifactCover(runId, artifactId, requireUserId());
        return Result.success();
    }

    @Operation(summary = "清除封面")
    @DeleteMapping("/runs/{runId}/cover")
    public Result<Void> clearCover(@PathVariable Long runId) {
        runService.setArtifactCover(runId, null, requireUserId());
        return Result.success();
    }

    @Operation(summary = "创建发布流")
    @PostMapping("/runs/{runId}/publish")
    public Result<Long> publish(@PathVariable Long runId,
                                @RequestBody(required = false) Map<String, Object> args) {
        return Result.success(runService.publish(runId, requireUserId(), args));
    }

    @Operation(summary = "另存为我的工作流")
    @PostMapping("/runs/{runId}/save-template")
    public Result<Object> saveTemplate(@PathVariable Long runId,
                                       @RequestBody(required = false) Map<String, String> body) {
        String name = body == null ? null : body.get("name");
        String description = body == null ? null : body.get("description");
        return Result.success(runService.saveAsTemplate(runId, requireUserId(), name, description));
    }

    @Operation(summary = "删除运行记录")
    @DeleteMapping("/runs/{runId}")
    public Result<Void> delete(@PathVariable Long runId) {
        runService.delete(runId, requireUserId());
        return Result.success();
    }

    private Long requireUserId() {
        Long userId = SecurityUtil.currentUserId();
        if (userId == null) {
            throw new BusinessException(401, "未登录");
        }
        return userId;
    }
}
