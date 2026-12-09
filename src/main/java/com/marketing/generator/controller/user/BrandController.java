package com.marketing.generator.controller.user;

import com.marketing.generator.common.Result;
import com.marketing.generator.common.SecurityUtil;
import com.marketing.generator.dto.BrandAssetDTO;
import com.marketing.generator.dto.BrandProfileDTO;
import com.marketing.generator.entity.BrandAsset;
import com.marketing.generator.entity.BrandProfile;
import com.marketing.generator.service.BrandService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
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
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * C 端品牌资产管理。
 */
@Tag(name = "品牌资产")
@SecurityRequirement(name = "Bearer JWT")
@RestController
@RequestMapping("/api/user/brands")
public class BrandController {

    private final BrandService brandService;

    public BrandController(BrandService brandService) {
        this.brandService = brandService;
    }

    @Operation(summary = "品牌列表")
    @GetMapping
    public Result<List<BrandProfile>> list() {
        return Result.success(brandService.list(SecurityUtil.currentUserId()));
    }

    @Operation(summary = "品牌详情")
    @GetMapping("/{id}")
    public Result<BrandProfile> detail(@Parameter(description = "品牌ID") @PathVariable Long id) {
        return Result.success(brandService.getOwned(id, SecurityUtil.currentUserId()));
    }

    @Operation(summary = "创建品牌")
    @PostMapping
    public Result<BrandProfile> create(@RequestBody @Valid BrandProfileDTO dto) {
        return Result.success(brandService.create(SecurityUtil.currentUserId(), dto));
    }

    @Operation(summary = "更新品牌")
    @PutMapping("/{id}")
    public Result<BrandProfile> update(@Parameter(description = "品牌ID") @PathVariable Long id,
                                       @RequestBody @Valid BrandProfileDTO dto) {
        return Result.success(brandService.update(id, SecurityUtil.currentUserId(), dto));
    }

    @Operation(summary = "删除品牌")
    @DeleteMapping("/{id}")
    public Result<Void> delete(@Parameter(description = "品牌ID") @PathVariable Long id) {
        brandService.delete(id, SecurityUtil.currentUserId());
        return Result.success();
    }

    @Operation(summary = "品牌素材列表")
    @GetMapping("/{id}/assets")
    public Result<List<BrandAsset>> assets(@Parameter(description = "品牌ID") @PathVariable Long id) {
        return Result.success(brandService.listAssets(id, SecurityUtil.currentUserId()));
    }

    @Operation(summary = "新增品牌素材")
    @PostMapping("/{id}/assets")
    public Result<BrandAsset> addAsset(@Parameter(description = "品牌ID") @PathVariable Long id,
                                       @RequestBody @Valid BrandAssetDTO dto) {
        return Result.success(brandService.addAsset(id, SecurityUtil.currentUserId(), dto));
    }

    @Operation(summary = "删除品牌素材")
    @DeleteMapping("/assets/{assetId}")
    public Result<Void> deleteAsset(@Parameter(description = "素材ID") @PathVariable Long assetId) {
        brandService.deleteAsset(assetId, SecurityUtil.currentUserId());
        return Result.success();
    }
}
