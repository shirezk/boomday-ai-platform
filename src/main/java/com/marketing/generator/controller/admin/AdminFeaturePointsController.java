package com.marketing.generator.controller.admin;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.marketing.generator.common.BusinessException;
import com.marketing.generator.common.Result;
import com.marketing.generator.entity.FeaturePoints;
import com.marketing.generator.mapper.FeaturePointsMapper;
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
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@Tag(name = "功能积分配置管理")
@SecurityRequirement(name = "Bearer JWT")
@RestController
@RequestMapping("/api/admin/feature-points")
public class AdminFeaturePointsController {

    private final FeaturePointsMapper featurePointsMapper;

    public AdminFeaturePointsController(FeaturePointsMapper featurePointsMapper) {
        this.featurePointsMapper = featurePointsMapper;
    }

    @Operation(summary = "查询全部功能积分配置", description = "返回全部功能积分配置（含禁用项）")
    @GetMapping("/list")
    public Result<List<FeaturePoints>> list() {
        return Result.success(featurePointsMapper.selectList(
                new LambdaQueryWrapper<FeaturePoints>()
                        .orderByAsc(FeaturePoints::getModule)
                        .orderByAsc(FeaturePoints::getId)));
    }

    @Operation(summary = "新增或更新功能积分配置", description = "有 id 更新，无 id 新增")
    @PostMapping("/save")
    public Result<Void> save(@RequestBody FeaturePoints dto) {
        if (dto.getFeatureCode() == null || dto.getFeatureCode().isBlank()) {
            throw new BusinessException(400, "featureCode 不能为空");
        }
        if (dto.getFeatureName() == null || dto.getFeatureName().isBlank()) {
            throw new BusinessException(400, "featureName 不能为空");
        }
        if (dto.getModule() == null || dto.getModule().isBlank()) {
            throw new BusinessException(400, "module 不能为空");
        }
        if (dto.getId() != null) {
            FeaturePoints exist = featurePointsMapper.selectById(dto.getId());
            if (exist == null) {
                throw new BusinessException(404, "配置不存在: " + dto.getId());
            }
            Long dup = featurePointsMapper.selectCount(
                    new LambdaQueryWrapper<FeaturePoints>()
                            .eq(FeaturePoints::getFeatureCode, dto.getFeatureCode())
                            .ne(FeaturePoints::getId, dto.getId()));
            if (dup != null && dup > 0) {
                throw new BusinessException(400, "featureCode 已存在: " + dto.getFeatureCode());
            }
            exist.setFeatureCode(dto.getFeatureCode());
            exist.setFeatureName(dto.getFeatureName());
            exist.setModule(dto.getModule());
            exist.setCategory(dto.getCategory());
            if (dto.getPointsCost() != null) {
                exist.setPointsCost(dto.getPointsCost());
            }
            if (dto.getEnabled() != null) {
                exist.setEnabled(dto.getEnabled());
            }
            exist.setRemark(dto.getRemark());
            featurePointsMapper.updateById(exist);
        } else {
            Long dup = featurePointsMapper.selectCount(
                    new LambdaQueryWrapper<FeaturePoints>()
                            .eq(FeaturePoints::getFeatureCode, dto.getFeatureCode()));
            if (dup != null && dup > 0) {
                throw new BusinessException(400, "featureCode 已存在: " + dto.getFeatureCode());
            }
            FeaturePoints entity = new FeaturePoints();
            entity.setFeatureCode(dto.getFeatureCode());
            entity.setFeatureName(dto.getFeatureName());
            entity.setModule(dto.getModule());
            entity.setCategory(dto.getCategory());
            entity.setPointsCost(dto.getPointsCost() == null ? 1 : dto.getPointsCost());
            entity.setEnabled(dto.getEnabled() == null ? 1 : dto.getEnabled());
            entity.setRemark(dto.getRemark());
            featurePointsMapper.insert(entity);
        }
        return Result.success();
    }

    @Operation(summary = "切换启用状态", description = "切换指定功能积分配置的 enabled 状态")
    @PostMapping("/{id}/toggle")
    public Result<Void> toggle(@Parameter(description = "配置ID") @PathVariable Long id) {
        FeaturePoints exist = featurePointsMapper.selectById(id);
        if (exist == null) {
            throw new BusinessException(404, "配置不存在: " + id);
        }
        int next = (exist.getEnabled() == null || exist.getEnabled() == 0) ? 1 : 0;
        exist.setEnabled(next);
        featurePointsMapper.updateById(exist);
        return Result.success();
    }

    @Operation(summary = "删除功能积分配置", description = "根据 ID 删除指定功能积分配置")
    @DeleteMapping("/{id}")
    public Result<Void> delete(@Parameter(description = "配置ID") @PathVariable Long id) {
        FeaturePoints exist = featurePointsMapper.selectById(id);
        if (exist == null) {
            throw new BusinessException(404, "配置不存在: " + id);
        }
        featurePointsMapper.deleteById(id);
        return Result.success();
    }
}
