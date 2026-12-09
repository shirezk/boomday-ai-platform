package com.marketing.generator.controller.admin;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.marketing.generator.common.Result;
import com.marketing.generator.common.SecurityUtil;
import com.marketing.generator.dto.PointsLogPageQuery;
import com.marketing.generator.dto.PointsLogVO;
import com.marketing.generator.dto.PointsRechargeDTO;
import com.marketing.generator.service.AdminService;
import com.marketing.generator.service.PointsService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springdoc.core.annotations.ParameterObject;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "积分管理")
@SecurityRequirement(name = "Bearer JWT")
@RestController
@RequestMapping("/api/admin")
public class AdminPointsController {

    private final PointsService pointsService;
    private final AdminService adminService;

    public AdminPointsController(PointsService pointsService, AdminService adminService) {
        this.pointsService = pointsService;
        this.adminService = adminService;
    }

    @Operation(summary = "积分充值", description = "为指定用户充值积分，并记录充值流水；已绑定 TOTP 的管理员需二次验证")
    @PostMapping("/users/{userId}/points")
    public Result<Void> recharge(@Parameter(description = "用户ID") @PathVariable Long userId,
                                 @RequestBody @Valid PointsRechargeDTO dto) {
        adminService.verifySensitiveActionIfBound(SecurityUtil.currentUserId(), dto.getTotpCode());
        pointsService.recharge(userId, dto.getAmount(), dto.getRemark());
        return Result.success();
    }

    @Operation(summary = "查询用户积分余额", description = "返回指定用户当前积分余额")
    @GetMapping("/users/{userId}/points")
    public Result<Integer> getBalance(@Parameter(description = "用户ID") @PathVariable Long userId) {
        return Result.success(pointsService.getBalance(userId));
    }

    @Operation(summary = "分页查询积分流水", description = "按用户ID/类型可选过滤分页查询积分变动流水")
    @GetMapping("/points/log")
    public Result<Page<PointsLogVO>> pageLog(@ParameterObject PointsLogPageQuery query) {
        return Result.success(pointsService.pageLog(query));
    }
}
