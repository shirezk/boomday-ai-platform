package com.marketing.generator.controller.admin;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.marketing.generator.common.BusinessException;
import com.marketing.generator.common.Result;
import com.marketing.generator.common.SecurityUtil;
import com.marketing.generator.dto.AdminMembershipAdjustDTO;
import com.marketing.generator.dto.MembershipStatsVO;
import com.marketing.generator.dto.OrderPageQuery;
import com.marketing.generator.dto.PointsAdjustDTO;
import com.marketing.generator.entity.CreditOrder;
import com.marketing.generator.entity.Membership;
import com.marketing.generator.entity.MembershipBenefit;
import com.marketing.generator.mapper.CreditOrderMapper;
import com.marketing.generator.mapper.MembershipBenefitMapper;
import com.marketing.generator.mapper.MembershipMapper;
import com.marketing.generator.service.AdminService;
import com.marketing.generator.service.MembershipCreditGrantService;
import com.marketing.generator.service.MembershipService;
import com.marketing.generator.service.PointsService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springdoc.core.annotations.ParameterObject;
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

@Tag(name = "会员管理")
@SecurityRequirement(name = "Bearer JWT")
@RestController
@RequestMapping("/api/admin/membership")
public class AdminMembershipController {

    private final MembershipService membershipService;
    private final PointsService pointsService;
    private final MembershipMapper membershipMapper;
    private final CreditOrderMapper creditOrderMapper;
    private final MembershipCreditGrantService membershipCreditGrantService;
    private final MembershipBenefitMapper membershipBenefitMapper;
    private final AdminService adminService;

    public AdminMembershipController(MembershipService membershipService,
                                     PointsService pointsService,
                                     MembershipMapper membershipMapper,
                                     CreditOrderMapper creditOrderMapper,
                                     MembershipCreditGrantService membershipCreditGrantService,
                                     MembershipBenefitMapper membershipBenefitMapper,
                                     AdminService adminService) {
        this.membershipService = membershipService;
        this.pointsService = pointsService;
        this.membershipMapper = membershipMapper;
        this.creditOrderMapper = creditOrderMapper;
        this.membershipCreditGrantService = membershipCreditGrantService;
        this.membershipBenefitMapper = membershipBenefitMapper;
        this.adminService = adminService;
    }

    /**
     * 同步会员等级配置到 membership_benefit，避免「等级配置」与「权益配置」两个入口数据不一致。
     */
    private void syncBenefit(Membership membership) {
        if (membership == null || membership.getLevel() == null) {
            return;
        }
        MembershipBenefit benefit = membershipBenefitMapper.selectOne(
                new LambdaQueryWrapper<MembershipBenefit>()
                        .eq(MembershipBenefit::getLevel, membership.getLevel())
                        .last("LIMIT 1"));
        if (benefit == null) {
            benefit = new MembershipBenefit();
            benefit.setLevel(membership.getLevel());
            benefit.setMonthlyCredits(membership.getMonthlyCredits());
            benefit.setDiscount(membership.getDiscount() == null
                    ? null : java.math.BigDecimal.valueOf(membership.getDiscount()));
            benefit.setEnabled(membership.getEnabled());
            membershipBenefitMapper.insert(benefit);
            return;
        }
        if (membership.getMonthlyCredits() != null) {
            benefit.setMonthlyCredits(membership.getMonthlyCredits());
        }
        if (membership.getDiscount() != null) {
            benefit.setDiscount(java.math.BigDecimal.valueOf(membership.getDiscount()));
        }
        if (membership.getEnabled() != null) {
            benefit.setEnabled(membership.getEnabled());
        }
        membershipBenefitMapper.updateById(benefit);
    }

    @Operation(summary = "会员等级配置列表")
    @GetMapping("/memberships")
    public Result<List<Membership>> listMemberships() {
        return Result.success(membershipMapper.selectList(new LambdaQueryWrapper<Membership>()
                .orderByAsc(Membership::getSortOrder)));
    }

    @Operation(summary = "更新会员等级配置")
    @PutMapping("/memberships/{id}")
    public Result<Void> updateMembership(@PathVariable Long id, @RequestBody Membership body) {
        Membership exists = membershipMapper.selectById(id);
        if (exists == null) {
            throw new BusinessException(404, "会员等级配置不存在");
        }
        body.setId(id);
        membershipMapper.updateById(body);
        syncBenefit(membershipMapper.selectById(id));
        return Result.success();
    }

    @Operation(summary = "新增会员等级配置")
    @PostMapping("/memberships")
    public Result<Membership> addMembership(@RequestBody Membership body) {
        if (body.getLevel() == null) {
            throw new BusinessException(400, "等级编号不能为空");
        }
        if (body.getName() == null || body.getName().isBlank()) {
            throw new BusinessException(400, "等级名称不能为空");
        }
        Membership exists = membershipMapper.selectOne(new LambdaQueryWrapper<Membership>()
                .eq(Membership::getLevel, body.getLevel()));
        if (exists != null) {
            throw new BusinessException(400, "等级编号已存在");
        }
        if (body.getMonthlyCredits() == null) body.setMonthlyCredits(0);
        if (body.getDiscount() == null) body.setDiscount(1.0);
        if (body.getPriceMonthly() == null) body.setPriceMonthly(0.0);
        if (body.getPriceYearly() == null) body.setPriceYearly(0.0);
        if (body.getSortOrder() == null) {
            Integer maxOrder = membershipMapper.selectObjs(new LambdaQueryWrapper<Membership>()
                    .orderByDesc(Membership::getSortOrder).last("LIMIT 1"))
                    .stream().map(o -> (Integer) o).findFirst().orElse(0);
            body.setSortOrder((maxOrder == null ? 0 : maxOrder) + 1);
        }
        if (body.getEnabled() == null) body.setEnabled(1);
        body.setId(null);
        membershipMapper.insert(body);
        syncBenefit(body);
        return Result.success(body);
    }

    @Operation(summary = "删除会员等级配置")
    @DeleteMapping("/memberships/{id}")
    public Result<Void> deleteMembership(@PathVariable Long id) {
        Membership exists = membershipMapper.selectById(id);
        if (exists == null) {
            throw new BusinessException(404, "会员等级配置不存在");
        }
        if (exists.getLevel() != null && exists.getLevel() == 1) {
            throw new BusinessException(400, "免费版等级不可删除");
        }
        membershipMapper.deleteById(id);
        return Result.success();
    }

    @Operation(summary = "所有订单列表(支持筛选)")
    @GetMapping("/orders")
    public Result<Page<CreditOrder>> orders(@ParameterObject OrderPageQuery query) {
        long current = query.getCurrent() == null ? 1L : query.getCurrent();
        long size = query.getSize() == null ? 10L : query.getSize();
        Page<CreditOrder> page = new Page<>(current, size);
        LambdaQueryWrapper<CreditOrder> wrapper = new LambdaQueryWrapper<>();
        if (query.getUserId() != null) {
            wrapper.eq(CreditOrder::getUserId, query.getUserId());
        }
        if (query.getPlanType() != null && !query.getPlanType().isBlank()) {
            wrapper.eq(CreditOrder::getPlanType, query.getPlanType());
        }
        if (query.getStatus() != null && !query.getStatus().isBlank()) {
            wrapper.eq(CreditOrder::getStatus, query.getStatus());
        }
        wrapper.orderByDesc(CreditOrder::getId);
        return Result.success(creditOrderMapper.selectPage(page, wrapper));
    }

    @Operation(summary = "订单退款", description = "会员订单回收当前会员权益，充值订单扣回对应积分；重复退款幂等")
    @PostMapping("/orders/{id}/refund")
    public Result<CreditOrder> refundOrder(@PathVariable Long id,
                                           @RequestBody(required = false) Map<String, String> body) {
        String remark = body == null ? null : body.get("remark");
        String totpCode = body == null ? null : body.get("totpCode");
        adminService.verifySensitiveActionIfBound(SecurityUtil.currentUserId(), totpCode);
        return Result.success(membershipService.refundOrder(id, remark));
    }

    @Operation(summary = "手动触发会员月度积分发放", description = "month 可选，格式 yyyy-MM，默认当月")
    @PostMapping("/credits/grant")
    public Result<Map<String, Object>> grantMonthlyCredits(@RequestBody(required = false) Map<String, String> body) {
        String month = body == null ? null : body.get("month");
        int granted = membershipCreditGrantService.grantForMonth(month);
        Map<String, Object> result = new java.util.LinkedHashMap<>();
        result.put("month", month == null || month.isBlank()
                ? java.time.YearMonth.now().toString() : month);
        result.put("granted", granted);
        return Result.success(result);
    }

    @Operation(summary = "手动调整用户积分", description = "amount>0 增加, amount<0 扣减")
    @PostMapping("/points/adjust")
    public Result<Void> adjustPoints(@RequestBody @Valid PointsAdjustDTO dto) {
        adminService.verifySensitiveActionIfBound(SecurityUtil.currentUserId(), dto.getTotpCode());
        int amount = dto.getAmount() == null ? 0 : dto.getAmount();
        String remark = dto.getRemark() == null || dto.getRemark().isBlank()
                ? "管理员手动调整" : dto.getRemark();
        if (amount > 0) {
            pointsService.recharge(dto.getUserId(), amount, remark, null, "admin");
        } else if (amount < 0) {
            pointsService.deduct(dto.getUserId(), -amount, null, null,
                    "管理员扣减: " + remark, "admin");
        } else {
            throw new BusinessException(400, "调整金额不能为0");
        }
        return Result.success();
    }

    @Operation(summary = "管理员手动调整用户会员等级", description = "body: userId, targetLevel, expireAt(可选); 不走订单流程")
    @PostMapping("/upgrade")
    public Result<Void> adjustMembership(@RequestBody @Valid AdminMembershipAdjustDTO dto) {
        adminService.verifySensitiveActionIfBound(SecurityUtil.currentUserId(), dto.getTotpCode());
        membershipService.adjustMembershipLevel(dto.getUserId(), dto.getTargetLevel(), dto.getExpireAt());
        return Result.success();
    }

    @Operation(summary = "会员统计(各等级用户数、收入统计)")
    @GetMapping("/stats")
    public Result<MembershipStatsVO> stats() {
        return Result.success(membershipService.getStats());
    }
}
