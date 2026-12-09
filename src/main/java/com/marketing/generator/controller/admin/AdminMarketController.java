package com.marketing.generator.controller.admin;

import com.marketing.generator.common.Result;
import com.marketing.generator.common.SecurityUtil;
import com.marketing.generator.dto.MarketTemplateCreateDTO;
import com.marketing.generator.dto.TemplateEffectVO;
import com.marketing.generator.entity.MarketTemplate;
import com.marketing.generator.entity.MarketTemplateVersion;
import com.marketing.generator.service.MarketTemplateService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.extern.slf4j.Slf4j;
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
import java.util.Map;

/**
 * 应用市场-管理端接口
 */
@Slf4j
@Tag(name = "应用市场管理")
@SecurityRequirement(name = "Bearer JWT")
@RestController
@RequestMapping("/api/admin/market")
public class AdminMarketController {

    private final MarketTemplateService marketTemplateService;

    public AdminMarketController(MarketTemplateService marketTemplateService) {
        this.marketTemplateService = marketTemplateService;
    }

    @Operation(summary = "全部模板列表", description = "含待审核，支持分类/状态/关键词筛选")
    @GetMapping("/templates")
    public Result<List<MarketTemplate>> templates(
            @Parameter(description = "分类") @RequestParam(required = false) String category,
            @Parameter(description = "状态: draft/pending/published/rejected") @RequestParam(required = false) String status,
            @Parameter(description = "关键词") @RequestParam(required = false) String keyword) {
        return Result.success(marketTemplateService.listAll(category, status, keyword));
    }

    @Operation(summary = "创建模板")
    @PostMapping("/templates")
    public Result<Long> create(@RequestBody @Valid MarketTemplateCreateDTO dto) {
        return Result.success(marketTemplateService.create(dto));
    }

    @Operation(summary = "更新模板")
    @PutMapping("/templates/{id}")
    public Result<Void> update(@Parameter(description = "模板ID") @PathVariable Long id,
                              @RequestBody @Valid MarketTemplateCreateDTO dto) {
        marketTemplateService.update(id, dto);
        return Result.success();
    }

    @Operation(summary = "删除模板")
    @DeleteMapping("/templates/{id}")
    public Result<Void> delete(@Parameter(description = "模板ID") @PathVariable Long id) {
        marketTemplateService.delete(id);
        return Result.success();
    }

    @Operation(summary = "设为推荐", description = "切换推荐状态")
    @PutMapping("/templates/{id}/recommend")
    public Result<Void> recommend(@Parameter(description = "模板ID") @PathVariable Long id) {
        marketTemplateService.toggleRecommend(id);
        return Result.success();
    }

    @Operation(summary = "统计", description = "总数、已发布、待审核、推荐数、各分类数、各状态数")
    @GetMapping("/stats")
    public Result<Map<String, Object>> stats() {
        return Result.success(marketTemplateService.stats());
    }

    @Operation(summary = "模板效果榜", description = "按模板聚合内容实际效果，供运营筛选优质模板")
    @GetMapping("/templates/effect-ranking")
    public Result<List<TemplateEffectVO>> effectRanking(
            @Parameter(description = "数量，默认20，最大50") @RequestParam(defaultValue = "20") int limit) {
        return Result.success(marketTemplateService.effectRanking(limit));
    }

    @Operation(summary = "B13 模板效果详情", description = "单个模板的效果指标明细，供运营排查模板实际表现")
    @GetMapping("/templates/{id}/effect")
    public Result<TemplateEffectVO> templateEffect(@Parameter(description = "模板ID") @PathVariable Long id) {
        return Result.success(marketTemplateService.effectOf(id));
    }

    @Operation(summary = "审核模板", description = "decision: published=上架 rejected=驳回，写入审核记录")
    @PostMapping("/templates/{id}/audit")
    public Result<Void> audit(@Parameter(description = "模板ID") @PathVariable Long id,
                              @Parameter(description = "决定: published/rejected") @RequestParam String decision,
                              @Parameter(description = "审核备注") @RequestParam(required = false) String note) {
        marketTemplateService.audit(id, decision, note, SecurityUtil.currentUserId());
        return Result.success();
    }

    @Operation(summary = "模板版本历史", description = "返回版本快照列表，用于差异展示与回滚")
    @GetMapping("/templates/{id}/versions")
    public Result<List<MarketTemplateVersion>> versions(@Parameter(description = "模板ID") @PathVariable Long id) {
        return Result.success(marketTemplateService.listVersions(id));
    }

    @Operation(summary = "回滚模板版本", description = "恢复到指定版本的配置，写入审核记录")
    @PostMapping("/templates/{id}/rollback")
    public Result<Void> rollback(@Parameter(description = "模板ID") @PathVariable Long id,
                                 @Parameter(description = "目标版本号") @RequestParam Integer targetVersion) {
        marketTemplateService.rollback(id, targetVersion, SecurityUtil.currentUserId());
        return Result.success();
    }
}
