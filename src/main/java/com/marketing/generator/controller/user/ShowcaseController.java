package com.marketing.generator.controller.user;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.marketing.generator.common.BusinessException;
import com.marketing.generator.common.Result;
import com.marketing.generator.common.SecurityUtil;
import com.marketing.generator.entity.CaseLibrary;
import com.marketing.generator.mapper.CaseLibraryMapper;
import com.marketing.generator.service.ShowcaseCoverService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "案例展示")
@RestController
@RequestMapping("/api/showcases")
public class ShowcaseController {

    private final CaseLibraryMapper caseLibraryMapper;
    private final ShowcaseCoverService showcaseCoverService;

    public ShowcaseController(CaseLibraryMapper caseLibraryMapper,
                              ShowcaseCoverService showcaseCoverService) {
        this.caseLibraryMapper = caseLibraryMapper;
        this.showcaseCoverService = showcaseCoverService;
    }

    @Operation(summary = "浏览案例列表")
    @GetMapping
    public Result<Page<CaseLibrary>> list(
            @RequestParam(defaultValue = "1") Long current,
            @RequestParam(defaultValue = "12") Long size,
            @RequestParam(required = false) String platform,
            @RequestParam(required = false) String type) {
        Page<CaseLibrary> page = new Page<>(current, size);
        LambdaQueryWrapper<CaseLibrary> wrapper = new LambdaQueryWrapper<CaseLibrary>()
                .eq(CaseLibrary::getEnabled, 1)
                .orderByDesc(CaseLibrary::getId);
        if (platform != null && !platform.isBlank()) {
            wrapper.eq(CaseLibrary::getPlatform, platform);
        }
        // 前端按内容形态筛选：图片/视频为固定平台，文案为其余文本类平台
        if ("image".equals(type)) {
            wrapper.eq(CaseLibrary::getPlatform, "AI图片生成");
        } else if ("video".equals(type)) {
            wrapper.eq(CaseLibrary::getPlatform, "AI视频生成");
        } else if ("text".equals(type)) {
            wrapper.notIn(CaseLibrary::getPlatform, "AI图片生成", "AI视频生成");
        }
        caseLibraryMapper.selectPage(page, wrapper);
        return Result.success(page);
    }

    @Operation(summary = "生成案例封面配图", description = "调用后台配置的图片模型生成封面并回写案例")
    @PostMapping("/{id}/cover")
    public Result<String> generateCover(@PathVariable Long id,
                                        @RequestParam(defaultValue = "false") boolean force) {
        if (SecurityUtil.currentUserId() == null) {
            throw new BusinessException(401, "请先登录后生成配图");
        }
        return Result.success(showcaseCoverService.generateCover(id, force));
    }
}
