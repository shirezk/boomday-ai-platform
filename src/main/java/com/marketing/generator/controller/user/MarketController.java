package com.marketing.generator.controller.user;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.marketing.generator.common.BusinessException;
import com.marketing.generator.common.Result;
import com.marketing.generator.common.SecurityUtil;
import com.marketing.generator.dto.MarketTemplateCreateDTO;
import com.marketing.generator.dto.MarketTemplatePageQuery;
import com.marketing.generator.dto.MarketTemplateVO;
import com.marketing.generator.dto.TemplateEffectVO;
import com.marketing.generator.entity.MarketCategory;
import com.marketing.generator.service.MarketTemplateService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.extern.slf4j.Slf4j;
import org.springdoc.core.annotations.ParameterObject;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

/**
 * 应用市场-用户侧接口
 */
@Slf4j
@Tag(name = "应用市场")
@SecurityRequirement(name = "Bearer JWT")
@RestController
@RequestMapping("/api/market")
public class MarketController {

    private final MarketTemplateService marketTemplateService;

    public MarketController(MarketTemplateService marketTemplateService) {
        this.marketTemplateService = marketTemplateService;
    }

    @Operation(summary = "模板列表", description = "支持分类筛选、关键词搜索与排序(popular/rating/latest)")
    @GetMapping("/templates")
    public Result<Page<MarketTemplateVO>> templates(@ParameterObject MarketTemplatePageQuery query) {
        return Result.success(marketTemplateService.browse(query));
    }

    @Operation(summary = "模板详情")
    @GetMapping("/templates/{id}")
    public Result<MarketTemplateVO> detail(@Parameter(description = "模板ID") @PathVariable Long id) {
        return Result.success(marketTemplateService.detail(id));
    }

    @Operation(summary = "分类列表")
    @GetMapping("/categories")
    public Result<List<MarketCategory>> categories() {
        return Result.success(marketTemplateService.categories());
    }

    @Operation(summary = "推荐模板", description = "返回推荐模板列表(最多6条)")
    @GetMapping("/recommended")
    public Result<List<MarketTemplateVO>> recommended() {
        return Result.success(marketTemplateService.recommended());
    }

    @Operation(summary = "模板效果榜", description = "按内容转化/曝光/使用量排序，数据来自发布内容的实际效果")
    @GetMapping("/templates/effect-ranking")
    public Result<List<TemplateEffectVO>> effectRanking(
            @Parameter(description = "数量，默认10，最大50") @RequestParam(defaultValue = "10") int limit) {
        return Result.success(marketTemplateService.effectRanking(limit));
    }

    @Operation(summary = "单模板效果", description = "查看某个模板聚合后的内容效果")
    @GetMapping("/templates/{id}/effect")
    public Result<TemplateEffectVO> effect(@Parameter(description = "模板ID") @PathVariable Long id) {
        return Result.success(marketTemplateService.effectOf(id));
    }

    @Operation(summary = "使用模板", description = "自增使用次数，返回预填参数JSON")
    @PostMapping("/templates/{id}/use")
    public Result<Map<String, Object>> use(@Parameter(description = "模板ID") @PathVariable Long id) {
        Long userId = SecurityUtil.currentUserId();
        if (userId == null) {
            throw new BusinessException(401, "未登录");
        }
        String templateConfig = marketTemplateService.useTemplate(id);
        return Result.success(Map.of("templateConfig", templateConfig == null ? "" : templateConfig));
    }

    @Operation(summary = "模板评分", description = "评分范围 0-5")
    @PostMapping("/templates/{id}/rate")
    public Result<Void> rate(@Parameter(description = "模板ID") @PathVariable Long id,
                             @RequestBody Map<String, Object> body) {
        Long userId = SecurityUtil.currentUserId();
        if (userId == null) {
            throw new BusinessException(401, "未登录");
        }
        Object ratingObj = body.get("rating");
        if (ratingObj == null) {
            throw new BusinessException(400, "rating不能为空");
        }
        double rating;
        try {
            rating = Double.parseDouble(String.valueOf(ratingObj));
        } catch (NumberFormatException e) {
            throw new BusinessException(400, "rating格式非法");
        }
        marketTemplateService.rate(id, userId, rating);
        return Result.success();
    }

    @Operation(summary = "创作者提交模板", description = "提交后状态为 pending 待运营审核")
    @PostMapping("/templates/submit")
    public Result<Long> submit(@RequestBody @Valid MarketTemplateCreateDTO dto) {
        Long userId = SecurityUtil.currentUserId();
        if (userId == null) {
            throw new BusinessException(401, "未登录");
        }
        return Result.success(marketTemplateService.submit(dto, userId));
    }
}
