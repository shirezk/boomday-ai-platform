package com.marketing.generator.controller.user;

import cn.hutool.json.JSONObject;
import com.marketing.generator.common.BusinessException;
import com.marketing.generator.common.Result;
import com.marketing.generator.common.SecurityUtil;
import com.marketing.generator.dto.WechatArticleBriefRequest;
import com.marketing.generator.dto.WechatArticleReviewRequest;
import com.marketing.generator.dto.WechatArticleWriteRequest;
import com.marketing.generator.service.WechatArticleProjectService;
import com.marketing.generator.service.WechatArticleService;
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
 * 公众号推文工作台：选题简报、正文写作、发布前质检与文章项目。
 */
@Tag(name = "公众号推文工作台")
@SecurityRequirement(name = "Bearer JWT")
@RestController
@RequestMapping("/api/wechat/article")
public class WechatArticleController {

    private final WechatArticleService wechatArticleService;
    private final WechatArticleProjectService projectService;

    public WechatArticleController(WechatArticleService wechatArticleService,
                                   WechatArticleProjectService projectService) {
        this.wechatArticleService = wechatArticleService;
        this.projectService = projectService;
    }

    @Operation(summary = "选题简报", description = "输出账号定位、3 个标题、文章大纲、金句与素材清单")
    @PostMapping("/brief")
    public Result<JSONObject> brief(@RequestBody WechatArticleBriefRequest req) {
        return Result.success(wechatArticleService.brief(requireUserId(), req));
    }

    @Operation(summary = "正文写作", description = "按选题简报生成公众号文章 Markdown")
    @PostMapping("/write")
    public Result<Map<String, Object>> write(@RequestBody WechatArticleWriteRequest req) {
        return Result.success(wechatArticleService.write(requireUserId(), req));
    }

    @Operation(summary = "发布前质检", description = "去 AI 味检查、评分与改写建议")
    @PostMapping("/review")
    public Result<JSONObject> review(@RequestBody WechatArticleReviewRequest req) {
        return Result.success(wechatArticleService.review(requireUserId(), req));
    }

    @Operation(summary = "创建文章项目")
    @PostMapping("/projects")
    public Result<Map<String, Object>> createProject(@RequestBody Map<String, Object> body) {
        return Result.success(projectService.create(requireUserId(), body));
    }

    @Operation(summary = "我的文章项目列表")
    @GetMapping("/projects")
    public Result<List<Map<String, Object>>> listProjects() {
        return Result.success(projectService.list(requireUserId()));
    }

    @Operation(summary = "文章项目详情")
    @GetMapping("/projects/{id}")
    public Result<Map<String, Object>> projectDetail(@PathVariable Long id) {
        return Result.success(projectService.detail(requireUserId(), id));
    }

    @Operation(summary = "更新文章项目")
    @PutMapping("/projects/{id}")
    public Result<Map<String, Object>> updateProject(@PathVariable Long id,
                                                     @RequestBody Map<String, Object> body) {
        return Result.success(projectService.update(requireUserId(), id, body));
    }

    @Operation(summary = "删除文章项目")
    @DeleteMapping("/projects/{id}")
    public Result<Void> deleteProject(@PathVariable Long id) {
        projectService.delete(requireUserId(), id);
        return Result.success();
    }

    private Long requireUserId() {
        Long userId = SecurityUtil.currentUserId();
        if (userId == null) {
            throw new BusinessException(401, "请先登录");
        }
        return userId;
    }
}
