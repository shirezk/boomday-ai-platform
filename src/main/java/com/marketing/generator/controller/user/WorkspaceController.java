package com.marketing.generator.controller.user;

import com.marketing.generator.common.Result;
import com.marketing.generator.common.SecurityUtil;
import com.marketing.generator.dto.WorkspaceVO;
import com.marketing.generator.entity.Workspace;
import com.marketing.generator.service.WorkspaceService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Tag(name = "B5 工作空间")
@SecurityRequirement(name = "Bearer JWT")
@RestController
@RequestMapping("/api/user/workspaces")
public class WorkspaceController {

    private final WorkspaceService workspaceService;

    public WorkspaceController(WorkspaceService workspaceService) {
        this.workspaceService = workspaceService;
    }

    @Operation(summary = "当前用户默认工作空间", description = "不存在时自动创建，供成员/订阅/配额页面使用")
    @GetMapping("/default")
    public Result<Map<String, Object>> defaultWorkspace() {
        Workspace workspace = workspaceService.ensureDefault(SecurityUtil.currentUserId());
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("id", workspace.getId());
        result.put("name", workspace.getName());
        result.put("plan", workspace.getPlan());
        result.put("seatLimit", workspace.getSeatLimit());
        return Result.success(result);
    }

    @Operation(summary = "我的工作空间列表")
    @GetMapping
    public Result<List<WorkspaceVO>> list() {
        List<WorkspaceVO> list = workspaceService.listWorkspaces(SecurityUtil.currentUserId()).stream()
                .map(WorkspaceVO::from)
                .toList();
        return Result.success(list);
    }

    @Operation(summary = "创建新的工作空间", description = "允许一人多个空间，名称非空且不超过50个字符")
    @PostMapping
    public Result<WorkspaceVO> create(@RequestBody Map<String, String> body) {
        String name = body == null ? null : body.get("name");
        Workspace workspace = workspaceService.createWorkspace(SecurityUtil.currentUserId(), name);
        return Result.success(WorkspaceVO.from(workspace));
    }
}
