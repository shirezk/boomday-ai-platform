package com.marketing.generator.controller.user;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.marketing.generator.common.BusinessException;
import com.marketing.generator.common.Result;
import com.marketing.generator.common.SecurityUtil;
import com.marketing.generator.dto.PromptGalleryVO;
import com.marketing.generator.dto.PromptRatingResultVO;
import com.marketing.generator.entity.SysPrompt;
import com.marketing.generator.mapper.SysPromptMapper;
import com.marketing.generator.service.prompt.PromptRatingService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.util.StringUtils;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.stream.Collectors;

/**
 * C 端提示词模板库
 * 复用 sys_prompt 表,仅查询 is_public=1 的记录
 */
@Tag(name = "提示词模板库")
@SecurityRequirement(name = "Bearer JWT")
@RestController
@RequestMapping("/api/user/prompts")
public class PromptGalleryController {

    private final SysPromptMapper sysPromptMapper;
    private final PromptRatingService promptRatingService;

    public PromptGalleryController(SysPromptMapper sysPromptMapper,
                                   PromptRatingService promptRatingService) {
        this.sysPromptMapper = sysPromptMapper;
        this.promptRatingService = promptRatingService;
    }

    @Operation(summary = "模板库列表", description = "分页查询 is_public=1 的提示词模板,支持分类与关键词过滤")
    @GetMapping("/gallery")
    public Result<Page<PromptGalleryVO>> gallery(
            @Parameter(description = "页码") @RequestParam(defaultValue = "1") Long page,
            @Parameter(description = "每页条数") @RequestParam(defaultValue = "12") Long size,
            @Parameter(description = "分类(可选)") @RequestParam(required = false) String category,
            @Parameter(description = "关键词(可选,模糊匹配名称/内容)") @RequestParam(required = false) String keyword) {

        Long userId = SecurityUtil.currentUserId();
        if (userId == null) {
            throw new BusinessException(401, "未登录");
        }

        Page<SysPrompt> p = new Page<>(page == null ? 1L : page, size == null ? 12L : size);
        LambdaQueryWrapper<SysPrompt> wrapper = new LambdaQueryWrapper<SysPrompt>()
                .eq(SysPrompt::getIsPublic, 1)
                .eq(SysPrompt::getEnabled, 1);
        if (StringUtils.hasText(category)) {
            wrapper.eq(SysPrompt::getCategory, category);
        }
        if (StringUtils.hasText(keyword)) {
            String kw = keyword.trim();
            wrapper.and(w -> w.like(SysPrompt::getName, kw)
                    .or().like(SysPrompt::getContent, kw));
        }
        wrapper.orderByDesc(SysPrompt::getUsageCount)
                .orderByDesc(SysPrompt::getId);
        sysPromptMapper.selectPage(p, wrapper);

        Page<PromptGalleryVO> result = new Page<>(p.getCurrent(), p.getSize(), p.getTotal());
        result.setRecords(p.getRecords().stream()
                .map(PromptGalleryVO::from)
                .collect(Collectors.toList()));
        return Result.success(result);
    }

    @Operation(summary = "分类列表", description = "返回 is_public=1 模板的 distinct category")
    @GetMapping("/categories")
    public Result<List<String>> categories() {
        Long userId = SecurityUtil.currentUserId();
        if (userId == null) {
            throw new BusinessException(401, "未登录");
        }
        LambdaQueryWrapper<SysPrompt> wrapper = new LambdaQueryWrapper<SysPrompt>()
                .eq(SysPrompt::getIsPublic, 1)
                .eq(SysPrompt::getEnabled, 1)
                .isNotNull(SysPrompt::getCategory)
                .ne(SysPrompt::getCategory, "");
        List<SysPrompt> prompts = sysPromptMapper.selectList(wrapper);
        List<String> categories = prompts.stream()
                .map(SysPrompt::getCategory)
                .filter(c -> c != null && !c.isBlank())
                .distinct()
                .sorted()
                .collect(Collectors.toList());
        return Result.success(categories);
    }

    @Operation(summary = "模板详情", description = "仅返回 is_public=1 的模板详情")
    @GetMapping("/{id}")
    public Result<PromptGalleryVO> detail(@Parameter(description = "模板ID") @PathVariable Long id) {
        Long userId = SecurityUtil.currentUserId();
        if (userId == null) {
            throw new BusinessException(401, "未登录");
        }
        SysPrompt prompt = sysPromptMapper.selectById(id);
        if (prompt == null || prompt.getIsPublic() == null || prompt.getIsPublic() != 1) {
            throw new BusinessException(404, "模板不存在或不可见");
        }
        return Result.success(PromptGalleryVO.from(prompt));
    }

    @Operation(summary = "使用模板", description = "usage_count+1,返回模板内容(含变量定义)")
    @PostMapping("/{id}/use")
    public Result<PromptGalleryVO> use(@Parameter(description = "模板ID") @PathVariable Long id) {
        Long userId = SecurityUtil.currentUserId();
        if (userId == null) {
            throw new BusinessException(401, "未登录");
        }
        SysPrompt prompt = sysPromptMapper.selectById(id);
        if (prompt == null || prompt.getIsPublic() == null || prompt.getIsPublic() != 1) {
            throw new BusinessException(404, "模板不存在或不可见");
        }
        // usage_count + 1 (使用原子 update,避免并发覆盖其他字段)
        sysPromptMapper.update(null, new LambdaUpdateWrapper<SysPrompt>()
                .eq(SysPrompt::getId, id)
                .setSql("usage_count = usage_count + 1"));
        // 重新查询以返回最新 usage_count
        SysPrompt latest = sysPromptMapper.selectById(id);
        return Result.success(PromptGalleryVO.from(latest));
    }

    @Operation(summary = "提示词评分", description = "对指定提示词模板进行 AI 质量评分，从 5 个维度打分并给出优化建议")
    @PostMapping("/{id}/rate")
    public Result<PromptRatingResultVO> rate(@Parameter(description = "模板ID") @PathVariable Long id) {
        Long userId = SecurityUtil.currentUserId();
        if (userId == null) {
            throw new BusinessException(401, "未登录");
        }
        return Result.success(promptRatingService.rateById(id));
    }

    @Operation(summary = "提示词内容评分", description = "直接输入提示词内容进行评分（不需要模板ID）")
    @PostMapping("/rate")
    public Result<PromptRatingResultVO> rateContent(@RequestBody java.util.Map<String, String> body) {
        Long userId = SecurityUtil.currentUserId();
        if (userId == null) {
            throw new BusinessException(401, "未登录");
        }
        String name = body == null ? null : body.get("name");
        String content = body == null ? null : body.get("content");
        if (content == null || content.isBlank()) {
            throw new BusinessException(400, "提示词内容不能为空");
        }
        return Result.success(promptRatingService.rateContent(null, name, content));
    }
}
