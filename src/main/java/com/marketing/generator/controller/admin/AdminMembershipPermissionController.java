package com.marketing.generator.controller.admin;

import cn.hutool.json.JSONUtil;
import com.marketing.generator.common.Result;
import com.marketing.generator.entity.MembershipBenefit;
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

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 会员等级权限映射。
 * 数据源统一为 membership_benefit.permission_codes，与运行时权限校验保持一致；
 * 旧的 membership_permission 表不再维护，避免管理员修改后不生效。
 */
@Tag(name = "会员权限映射")
@SecurityRequirement(name = "Bearer JWT")
@RestController
@RequestMapping("/api/admin/membership/permissions")
public class AdminMembershipPermissionController {

    private final MembershipBenefitService membershipBenefitService;

    public AdminMembershipPermissionController(MembershipBenefitService membershipBenefitService) {
        this.membershipBenefitService = membershipBenefitService;
    }

    @Operation(summary = "查询全部等级权限映射", description = "返回所有会员等级对应的功能权限码列表")
    @GetMapping
    public Result<Map<Integer, List<String>>> getAllMappings() {
        Map<Integer, List<String>> mappings = new LinkedHashMap<>();
        for (MembershipBenefit benefit : membershipBenefitService.getAll()) {
            if (benefit.getLevel() != null) {
                mappings.put(benefit.getLevel(),
                        membershipBenefitService.getPermissionCodes(benefit.getLevel()));
            }
        }
        // 确保基础等级存在，即使尚未配置权益
        for (int level = 1; level <= 3; level++) {
            mappings.putIfAbsent(level, new ArrayList<>());
        }
        return Result.success(mappings);
    }

    @Operation(summary = "查询指定等级的权限码列表", description = "根据会员等级返回权益配置中的权限码")
    @GetMapping("/{level}")
    public Result<List<String>> getByLevel(@PathVariable Integer level) {
        return Result.success(membershipBenefitService.getPermissionCodes(level));
    }

    @Operation(summary = "更新指定等级的权限码", description = "写入 membership_benefit.permission_codes，保存后立即生效")
    @PutMapping("/{level}")
    public Result<Void> update(@PathVariable Integer level, @RequestBody List<String> codes) {
        MembershipBenefit benefit = new MembershipBenefit();
        benefit.setLevel(level);
        benefit.setPermissionCodes(JSONUtil.toJsonStr(codes == null ? List.of() : codes));
        benefit.setEnabled(1);
        membershipBenefitService.saveOrUpdate(benefit);
        return Result.success(null);
    }
}
