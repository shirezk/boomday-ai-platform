package com.marketing.generator.controller.user;

import com.marketing.generator.common.BusinessException;
import com.marketing.generator.common.Result;
import com.marketing.generator.common.SecurityUtil;
import com.marketing.generator.dto.PointsEstimateDTO;
import com.marketing.generator.dto.PointsEstimateVO;
import com.marketing.generator.service.FeaturePointsService;
import com.marketing.generator.service.MembershipBenefitService;
import com.marketing.generator.service.PointsService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.extern.slf4j.Slf4j;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.LinkedHashMap;
import java.util.Map;

@Tag(name = "积分预估")
@Slf4j
@RestController
@RequestMapping("/api/points")
@SecurityRequirement(name = "Bearer JWT")
public class UserPointsController {

    private final PointsService pointsService;
    private final FeaturePointsService featurePointsService;
    private final MembershipBenefitService membershipBenefitService;

    public UserPointsController(PointsService pointsService,
                                FeaturePointsService featurePointsService,
                                MembershipBenefitService membershipBenefitService) {
        this.pointsService = pointsService;
        this.featurePointsService = featurePointsService;
        this.membershipBenefitService = membershipBenefitService;
    }

    @Operation(summary = "预估积分消耗（旧接口，按模型计费）", deprecated = true)
    @PostMapping("/estimate")
    public Result<PointsEstimateVO> estimate(@RequestBody PointsEstimateDTO dto) {
        return Result.success(pointsService.estimateCost(dto));
    }

    @Operation(summary = "按功能编码预估积分消耗", description = "返回功能是否启用、用户是否有权限、单次消耗、是否充足")
    @GetMapping("/estimate-by-feature")
    public Result<Map<String, Object>> estimateByFeature(
            @Parameter(description = "功能编码") @RequestParam String featureCode) {
        boolean featureEnabled = featurePointsService.isFeatureEnabled(featureCode);
        int baseCost = featurePointsService.getCost(featureCode);
        Long userId = SecurityUtil.currentUserId();
        int balance = pointsService.getBalance(userId);
        // 预估展示折后单价，与实际扣费口径保持一致（实际扣费在 PointsService 内按会员折扣计算）
        BigDecimal discount = membershipBenefitService.getDiscount(userId);
        int cost = BigDecimal.valueOf(baseCost)
                .multiply(discount)
                .setScale(0, RoundingMode.HALF_UP)
                .intValue();
        boolean sufficient = balance >= cost;

        // 检查用户是否有该功能权限（会员权益 + 手动授权）
        boolean hasPermission = false;
        if (userId != null) {
            hasPermission = membershipBenefitService.checkFeaturePermission(userId, featureCode);
        }

        log.info("[estimateByFeature] featureCode={}, userId={}, enabled={}, hasPermission={}, baseCost={}, discount={}, cost={}, balance={}",
                featureCode, userId, featureEnabled, hasPermission, baseCost, discount, cost, balance);

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("enabled", featureEnabled);
        result.put("hasPermission", hasPermission);
        result.put("cost", cost);
        result.put("baseCost", baseCost);
        result.put("discount", discount);
        result.put("balance", balance);
        result.put("sufficient", sufficient);

        return Result.success(result);
    }
}
