package com.marketing.generator.controller.admin;

import cn.hutool.json.JSONUtil;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.marketing.generator.common.BusinessException;
import com.marketing.generator.common.Result;
import com.marketing.generator.entity.Membership;
import com.marketing.generator.entity.MembershipBenefit;
import com.marketing.generator.mapper.MembershipMapper;
import com.marketing.generator.service.MembershipBenefitService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@Tag(name = "管理后台-会员权益配置")
@SecurityRequirement(name = "Bearer JWT")
@RestController
@RequestMapping("/api/admin/membership/benefits")
public class AdminMembershipBenefitController {

    private final MembershipBenefitService membershipBenefitService;
    private final MembershipMapper membershipMapper;

    public AdminMembershipBenefitController(MembershipBenefitService membershipBenefitService,
                                            MembershipMapper membershipMapper) {
        this.membershipBenefitService = membershipBenefitService;
        this.membershipMapper = membershipMapper;
    }

    @Operation(summary = "获取全部等级权益配置")
    @GetMapping
    public Result<List<MembershipBenefit>> list() {
        return Result.success(membershipBenefitService.getAll());
    }

    @Operation(summary = "获取指定等级权益配置")
    @GetMapping("/{level}")
    public Result<MembershipBenefit> get(@PathVariable Integer level) {
        return Result.success(membershipBenefitService.getByLevel(level));
    }

    @Operation(summary = "保存/更新指定等级权益配置")
    @PutMapping("/{level}")
    public Result<Void> save(@PathVariable Integer level, @RequestBody MembershipBenefit benefit) {
        if (level == null || level < 1) {
            throw new BusinessException(400, "会员等级必须为正整数");
        }
        // 校验权限码是否真实存在，避免写入拼写错误导致用户永久无权限
        if (benefit.getPermissionCodes() != null && !benefit.getPermissionCodes().isBlank()) {
            java.util.List<String> codes;
            try {
                codes = JSONUtil.toList(benefit.getPermissionCodes(), String.class);
            } catch (Exception e) {
                throw new BusinessException(400, "权限码列表格式不正确，应为 JSON 字符串数组");
            }
            java.util.List<String> unknown = membershipBenefitService.findUnknownPermissionCodes(codes);
            if (!unknown.isEmpty()) {
                throw new BusinessException(400, "存在无效权限码: " + String.join(", ", unknown));
            }
        }
        benefit.setLevel(level);
        membershipBenefitService.saveOrUpdate(benefit);
        // 同步会员等级配置中的月度积分/折扣/启用状态，保持两个入口一致
        Membership membership = membershipMapper.selectOne(new LambdaQueryWrapper<Membership>()
                .eq(Membership::getLevel, level)
                .last("LIMIT 1"));
        if (membership != null) {
            boolean changed = false;
            if (benefit.getMonthlyCredits() != null) {
                membership.setMonthlyCredits(benefit.getMonthlyCredits());
                changed = true;
            }
            if (benefit.getDiscount() != null) {
                membership.setDiscount(benefit.getDiscount().doubleValue());
                changed = true;
            }
            if (benefit.getEnabled() != null) {
                membership.setEnabled(benefit.getEnabled());
                changed = true;
            }
            if (changed) {
                membershipMapper.updateById(membership);
            }
        }
        return Result.success();
    }
}
