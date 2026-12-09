package com.marketing.generator.controller.user;

import com.marketing.generator.common.Result;
import com.marketing.generator.common.SecurityUtil;
import com.marketing.generator.dto.WorkspaceMemberAddRequest;
import com.marketing.generator.dto.WorkspaceMemberCandidateVO;
import com.marketing.generator.dto.WorkspaceMemberRoleRequest;
import com.marketing.generator.dto.WorkspaceMemberVO;
import com.marketing.generator.service.WorkspaceMemberService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@Tag(name = "B5 工作空间成员")
@SecurityRequirement(name = "Bearer JWT")
@RestController
@RequestMapping("/api/user/workspaces/{workspaceId}/members")
public class WorkspaceMemberController {

    private final WorkspaceMemberService workspaceMemberService;

    public WorkspaceMemberController(WorkspaceMemberService workspaceMemberService) {
        this.workspaceMemberService = workspaceMemberService;
    }

    @Operation(summary = "成员列表")
    @GetMapping
    public Result<List<WorkspaceMemberVO>> list(@PathVariable Long workspaceId) {
        return Result.success(workspaceMemberService.list(workspaceId, SecurityUtil.currentUserId()));
    }

    @Operation(summary = "搜索可邀请用户", description = "按邮箱/昵称/用户名搜索，排除已是成员的账号")
    @GetMapping("/search")
    public Result<List<WorkspaceMemberCandidateVO>> search(@PathVariable Long workspaceId,
                                                           @RequestParam String keyword) {
        return Result.success(workspaceMemberService.searchCandidates(
                workspaceId, SecurityUtil.currentUserId(), keyword));
    }

    @Operation(summary = "添加成员", description = "仅所有者/管理员可操作；受席位数上限约束")
    @PostMapping
    public Result<WorkspaceMemberVO> add(@PathVariable Long workspaceId,
                                         @RequestBody @Valid WorkspaceMemberAddRequest request) {
        return Result.success(workspaceMemberService.add(workspaceId, SecurityUtil.currentUserId(), request));
    }

    @Operation(summary = "修改成员角色")
    @PutMapping("/{memberId}/role")
    public Result<Void> updateRole(@PathVariable Long workspaceId,
                                   @PathVariable Long memberId,
                                   @RequestBody @Valid WorkspaceMemberRoleRequest request) {
        workspaceMemberService.updateRole(workspaceId, memberId, SecurityUtil.currentUserId(), request.getRole());
        return Result.success();
    }

    @Operation(summary = "移除成员")
    @DeleteMapping("/{memberId}")
    public Result<Void> remove(@PathVariable Long workspaceId, @PathVariable Long memberId) {
        workspaceMemberService.remove(workspaceId, memberId, SecurityUtil.currentUserId());
        return Result.success();
    }
}
