package com.marketing.generator.controller.user;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.marketing.generator.common.BusinessException;
import com.marketing.generator.common.Result;
import com.marketing.generator.common.SecurityUtil;
import com.marketing.generator.dto.MembershipInfoVO;
import com.marketing.generator.dto.MembershipPlanVO;
import com.marketing.generator.dto.MembershipUpgradeDTO;
import com.marketing.generator.dto.PointsLogVO;
import com.marketing.generator.dto.UsageStatsVO;
import com.marketing.generator.entity.CreditOrder;
import com.marketing.generator.entity.CreditRechargePlan;
import com.marketing.generator.entity.MembershipBenefit;
import com.marketing.generator.service.CreditRechargeService;
import com.marketing.generator.service.ExperienceModeService;
import com.marketing.generator.service.MembershipBenefitService;
import com.marketing.generator.service.MembershipService;
import com.marketing.generator.service.UserOrderService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import lombok.Data;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@Tag(name = "会员与积分充值")
@SecurityRequirement(name = "Bearer JWT")
@RestController
@RequestMapping("/api/membership")
public class MembershipController {

    private final MembershipService membershipService;
    private final CreditRechargeService creditRechargeService;
    private final MembershipBenefitService membershipBenefitService;
    private final UserOrderService userOrderService;
    private final ExperienceModeService experienceModeService;

    public MembershipController(MembershipService membershipService,
                                 CreditRechargeService creditRechargeService,
                                 MembershipBenefitService membershipBenefitService,
                                 UserOrderService userOrderService,
                                 ExperienceModeService experienceModeService) {
        this.membershipService = membershipService;
        this.creditRechargeService = creditRechargeService;
        this.membershipBenefitService = membershipBenefitService;
        this.userOrderService = userOrderService;
        this.experienceModeService = experienceModeService;
    }

    @Operation(summary = "当前用户会员信息")
    @GetMapping("/info")
    public Result<MembershipInfoVO> info() {
        Long userId = currentUserId();
        return Result.success(membershipService.getMembershipInfo(userId));
    }

    @Operation(summary = "会员权益配置列表", description = "返回全部 4 档会员权益配置，用于前端展示权益摘要与模型灰显")
    @GetMapping("/benefits")
    public Result<List<MembershipBenefit>> benefits() {
        return Result.success(membershipBenefitService.getAll());
    }

    @Operation(summary = "会员套餐列表")
    @GetMapping("/plans")
    public Result<List<MembershipPlanVO>> plans() {
        return Result.success(membershipService.getPlans());
    }

    @Operation(summary = "创建会员升级订单", description = "body: planId, period(monthly/yearly); 创建 pending 订单，返回订单信息用于跳转支付页")
    @PostMapping("/orders")
    public Result<CreditOrder> createOrder(@RequestBody @Valid MembershipUpgradeDTO dto) {
        Long userId = currentUserId();
        return Result.success(membershipService.createUpgradeOrder(userId, dto.getPlanId(), dto.getPeriod()));
    }

    @Operation(summary = "支付会员订单", description = "标记订单为已支付并立即生效会员权益；后续接入支付宝时在此接口内调用支付宝下单/回调")
    @PostMapping("/orders/{orderId}/pay")
    public Result<CreditOrder> payMembershipOrder(@PathVariable Long orderId) {
        experienceModeService.assertSimulatedPayAllowed();
        return Result.success(membershipService.payMembershipOrder(orderId, currentUserId()));
    }

    @Operation(summary = "查询订单详情", description = "根据订单ID返回订单详情，用于支付页轮询支付状态")
    @GetMapping("/orders/{orderId}")
    public Result<CreditOrder> getOrder(@PathVariable Long orderId) {
        CreditOrder order = creditRechargeService.getOrderDetail(orderId);
        if (order == null) {
            throw new BusinessException(404, "订单不存在");
        }
        Long userId = currentUserId();
        if (!order.getUserId().equals(userId)) {
            throw new BusinessException(403, "无权查看他人订单");
        }
        return Result.success(order);
    }

    @Operation(summary = "用户订单列表(会员+充值)", description = "分页查询当前用户全部订单, 可按状态筛选 pending/paid/cancelled/refunded")
    @GetMapping("/orders/list")
    public Result<Page<CreditOrder>> orderList(@RequestParam(defaultValue = "1") int page,
                                                @RequestParam(defaultValue = "10") int size,
                                                @RequestParam(required = false) String status) {
        Long userId = currentUserId();
        return Result.success(userOrderService.listUserOrders(userId, page, size, status));
    }

    @Operation(summary = "取消订单", description = "仅 pending 状态订单可取消; 同一用户每日最多取消 8 次")
    @PostMapping("/orders/{orderId}/cancel")
    public Result<Void> cancelOrder(@PathVariable Long orderId) {
        Long userId = currentUserId();
        userOrderService.cancelOrder(userId, orderId);
        return Result.success();
    }

    @Operation(summary = "升级会员", description = "body: planId, period(monthly/yearly); 模拟支付后立即生效")
    @PostMapping("/upgrade")
    public Result<CreditOrder> upgrade(@RequestBody @Valid MembershipUpgradeDTO dto) {
        experienceModeService.assertSimulatedPayAllowed();
        Long userId = currentUserId();
        return Result.success(membershipService.upgradeMembership(userId, dto.getPlanId(), dto.getPeriod()));
    }

    @Operation(summary = "积分充值套餐列表")
    @GetMapping("/credits/plans")
    public Result<List<CreditRechargePlan>> rechargePlans() {
        return Result.success(creditRechargeService.getRechargePlans());
    }

    @Operation(summary = "创建充值订单", description = "body: planId")
    @PostMapping("/credits/recharge")
    public Result<CreditOrder> recharge(@RequestBody @Valid RechargePlanDTO dto) {
        Long userId = currentUserId();
        return Result.success(creditRechargeService.createRechargeOrder(userId, dto.getPlanId()));
    }

    @Operation(summary = "模拟支付订单", description = "直接标记为已支付, 并增加积分")
    @PostMapping("/credits/orders/{orderId}/pay")
    public Result<CreditOrder> payOrder(@PathVariable Long orderId) {
        experienceModeService.assertSimulatedPayAllowed();
        return Result.success(creditRechargeService.payOrder(orderId));
    }

    @Operation(summary = "用户订单列表")
    @GetMapping("/credits/orders")
    public Result<Page<CreditOrder>> orders(@RequestParam(defaultValue = "1") int page,
                                             @RequestParam(defaultValue = "10") int size) {
        Long userId = currentUserId();
        return Result.success(creditRechargeService.getOrders(userId, page, size));
    }

    @Operation(summary = "账单明细", description = "返回指定日期范围内的积分变动明细, 用于前端导出CSV")
    @GetMapping("/credits/bill")
    public Result<List<PointsLogVO>> bill(@RequestParam(required = false) String startDate,
                                           @RequestParam(required = false) String endDate) {
        Long userId = currentUserId();
        return Result.success(creditRechargeService.exportBill(userId, startDate, endDate));
    }

    @Operation(summary = "用量统计", description = "按模块统计消耗(用于饼图), 本月消耗, 累计消耗")
    @GetMapping("/credits/usage")
    public Result<UsageStatsVO> usage() {
        Long userId = currentUserId();
        return Result.success(creditRechargeService.getUsageStats(userId));
    }

    private Long currentUserId() {
        Long userId = SecurityUtil.currentUserId();
        if (userId == null) {
            throw new BusinessException(401, "未登录");
        }
        return userId;
    }

    @Data
    public static class RechargePlanDTO {
        @NotNull(message = "套餐ID不能为空")
        private Long planId;
    }
}
