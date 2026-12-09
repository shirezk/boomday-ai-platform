package com.marketing.generator.controller.user;

import com.marketing.generator.common.BusinessException;
import com.marketing.generator.common.Result;
import com.marketing.generator.common.SecurityUtil;
import com.marketing.generator.dto.XhsCoverPlanRequest;
import com.marketing.generator.dto.XhsPinnedCommentRequest;
import com.marketing.generator.dto.XhsReviewRequest;
import com.marketing.generator.dto.XhsReviewResult;
import com.marketing.generator.dto.XhsRewriteRequest;
import com.marketing.generator.dto.XhsTopicPlanRequest;
import com.marketing.generator.service.XhsContentService;
import com.marketing.generator.service.XhsNoteProjectService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.DeleteMapping;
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
 * 小红书内容工作台：发布前质检、改写、选题、封面与置顶评论。
 */
@Tag(name = "小红书内容工作台")
@SecurityRequirement(name = "Bearer JWT")
@RestController
@RequestMapping("/api/xhs")
public class XhsStudioController {

    private final XhsContentService xhsContentService;
    private final XhsNoteProjectService xhsNoteProjectService;

    public XhsStudioController(XhsContentService xhsContentService,
                               XhsNoteProjectService xhsNoteProjectService) {
        this.xhsContentService = xhsContentService;
        this.xhsNoteProjectService = xhsNoteProjectService;
    }

    @Operation(summary = "创建笔记项目")
    @PostMapping("/projects")
    public Result<Map<String, Object>> createProject(@RequestBody Map<String, Object> body) {
        return Result.success(xhsNoteProjectService.create(requireUserId(), body));
    }

    @Operation(summary = "我的笔记项目列表")
    @GetMapping("/projects")
    public Result<List<Map<String, Object>>> listProjects() {
        return Result.success(xhsNoteProjectService.list(requireUserId()));
    }

    @Operation(summary = "笔记项目详情")
    @GetMapping("/projects/{id}")
    public Result<Map<String, Object>> projectDetail(@PathVariable Long id) {
        return Result.success(xhsNoteProjectService.detail(requireUserId(), id));
    }

    @Operation(summary = "更新笔记项目")
    @PutMapping("/projects/{id}")
    public Result<Map<String, Object>> updateProject(@PathVariable Long id,
                                                     @RequestBody Map<String, Object> body) {
        return Result.success(xhsNoteProjectService.update(requireUserId(), id, body));
    }

    @Operation(summary = "删除笔记项目")
    @DeleteMapping("/projects/{id}")
    public Result<Void> deleteProject(@PathVariable Long id) {
        xhsNoteProjectService.delete(requireUserId(), id);
        return Result.success();
    }

    @Operation(summary = "发布前质检", description = "规则检测 + AI 评分，返回标题五维、合规红线、AI 痕迹、内容质量与改写建议")
    @PostMapping("/review")
    public Result<XhsReviewResult> review(@RequestBody XhsReviewRequest req) {
        return Result.success(xhsContentService.review(requireUserId(), req));
    }

    @Operation(summary = "一键改写", description = "按小红书规则改写标题、正文与标签")
    @PostMapping("/rewrite")
    public Result<Map<String, Object>> rewrite(@RequestBody XhsRewriteRequest req) {
        return Result.success(xhsContentService.rewrite(requireUserId(), req));
    }

    @Operation(summary = "选题简报", description = "输出选题三问、5 个选题方向与 10 天选题矩阵")
    @PostMapping("/topic-plan")
    public Result<Map<String, Object>> topicPlan(@RequestBody XhsTopicPlanRequest req) {
        return Result.success(xhsContentService.topicPlan(requireUserId(), req));
    }

    @Operation(summary = "封面策划", description = "输出封面类型、文案、构图、配色与生图 Prompt")
    @PostMapping("/cover-plan")
    public Result<Map<String, Object>> coverPlan(@RequestBody XhsCoverPlanRequest req) {
        return Result.success(xhsContentService.coverPlan(requireUserId(), req));
    }

    @Operation(summary = "置顶评论", description = "生成发布后立即使用的置顶评论，补充正文没说的实用信息")
    @PostMapping("/pinned-comment")
    public Result<Map<String, Object>> pinnedComment(@RequestBody XhsPinnedCommentRequest req) {
        return Result.success(xhsContentService.pinnedComment(requireUserId(), req));
    }

    private Long requireUserId() {
        Long userId = SecurityUtil.currentUserId();
        if (userId == null) {
            throw new BusinessException(401, "请先登录");
        }
        return userId;
    }
}
