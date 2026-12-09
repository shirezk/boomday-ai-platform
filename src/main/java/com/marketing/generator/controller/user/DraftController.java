package com.marketing.generator.controller.user;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.marketing.generator.common.BusinessException;
import com.marketing.generator.common.Result;
import com.marketing.generator.common.SecurityUtil;
import com.marketing.generator.dto.draft.DraftVO;
import com.marketing.generator.dto.draft.SaveDraftDTO;
import com.marketing.generator.service.DraftService;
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
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 草稿箱 - 用户侧接口
 */
@Tag(name = "草稿箱")
@SecurityRequirement(name = "Bearer JWT")
@RestController
@RequestMapping("/api/user/drafts")
public class DraftController {

    private final DraftService draftService;

    public DraftController(DraftService draftService) {
        this.draftService = draftService;
    }

    @Operation(summary = "草稿列表", description = "按 keyword 模糊匹配标题，按最后编辑时间倒序")
    @GetMapping
    public Result<Page<DraftVO>> list(
            @Parameter(description = "关键词(模糊匹配标题)") @RequestParam(required = false) String keyword,
            @Parameter(description = "页码") @RequestParam(defaultValue = "1") int page,
            @Parameter(description = "每页数量") @RequestParam(defaultValue = "10") int size) {
        Long userId = requireLogin();
        return Result.success(draftService.listDrafts(userId, keyword, page, size));
    }

    @Operation(summary = "草稿详情")
    @GetMapping("/{id}")
    public Result<DraftVO> detail(@Parameter(description = "草稿ID") @PathVariable Long id) {
        Long userId = requireLogin();
        return Result.success(draftService.getDraft(id, userId));
    }

    @Operation(summary = "保存草稿", description = "id 为空则新建，非空则更新")
    @PostMapping("/save")
    public Result<Long> save(@RequestBody SaveDraftDTO dto) {
        Long userId = requireLogin();
        return Result.success(draftService.saveDraft(dto, userId));
    }

    @Operation(summary = "删除草稿")
    @DeleteMapping("/{id}")
    public Result<Void> delete(@Parameter(description = "草稿ID") @PathVariable Long id) {
        Long userId = requireLogin();
        draftService.deleteDraft(id, userId);
        return Result.success();
    }

    @Operation(summary = "批量删除草稿", description = "仅删除属于当前用户的草稿")
    @PostMapping("/batch-delete")
    public Result<Void> batchDelete(@RequestBody List<Long> ids) {
        Long userId = requireLogin();
        draftService.batchDelete(ids, userId);
        return Result.success();
    }

    private Long requireLogin() {
        Long userId = SecurityUtil.currentUserId();
        if (userId == null) {
            throw new BusinessException(401, "未登录");
        }
        return userId;
    }
}
