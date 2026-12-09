package com.marketing.generator.controller.admin;

import cn.hutool.json.JSONUtil;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.marketing.generator.common.BusinessException;
import com.marketing.generator.common.Result;
import com.marketing.generator.common.SecurityUtil;
import com.marketing.generator.entity.SysAdmin;
import com.marketing.generator.entity.SysConfigVersion;
import com.marketing.generator.mapper.SysAdminMapper;
import com.marketing.generator.mapper.SysConfigVersionMapper;
import com.marketing.generator.service.SysConfigService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.util.StringUtils;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

/**
 * 平台配置中心
 * 配置持久化到 sys_config 表, 重启不丢失；每次保存生成版本快照，支持回滚。
 */
@Tag(name = "管理后台-平台配置")
@SecurityRequirement(name = "Bearer JWT")
@RestController
@RequestMapping("/api/admin/config")
public class AdminConfigCenterController {

    private static final int MAX_VERSIONS = 50;
    private static final List<String> ALLOWED_GROUPS = List.of("billing", "membership", "system");

    private final SysConfigService sysConfigService;
    private final SysConfigVersionMapper sysConfigVersionMapper;
    private final SysAdminMapper sysAdminMapper;

    public AdminConfigCenterController(SysConfigService sysConfigService,
                                       SysConfigVersionMapper sysConfigVersionMapper,
                                       SysAdminMapper sysAdminMapper) {
        this.sysConfigService = sysConfigService;
        this.sysConfigVersionMapper = sysConfigVersionMapper;
        this.sysAdminMapper = sysAdminMapper;
    }

    @Operation(summary = "计费规则配置", description = "获取当前计费规则配置")
    @GetMapping("/billing")
    public Result<Map<String, Object>> getBilling() {
        return Result.success(sysConfigService.getGroup("billing"));
    }

    @Operation(summary = "更新计费规则", description = "更新计费规则配置并生成版本快照")
    @PutMapping("/billing")
    public Result<Void> updateBilling(@RequestBody Map<String, Object> body) {
        sysConfigService.setGroup("billing", body);
        saveVersion("billing", "更新计费规则");
        return Result.success();
    }

    @Operation(summary = "会员配置", description = "获取当前会员配置")
    @GetMapping("/membership")
    public Result<Map<String, Object>> getMembership() {
        return Result.success(sysConfigService.getGroup("membership"));
    }

    @Operation(summary = "更新会员配置", description = "更新会员配置并生成版本快照")
    @PutMapping("/membership")
    public Result<Void> updateMembership(@RequestBody Map<String, Object> body) {
        sysConfigService.setGroup("membership", body);
        saveVersion("membership", "更新会员配置");
        return Result.success();
    }

    @Operation(summary = "系统参数", description = "获取当前系统参数")
    @GetMapping("/system")
    public Result<Map<String, Object>> getSystem() {
        return Result.success(sysConfigService.getGroup("system"));
    }

    @Operation(summary = "更新系统参数", description = "更新系统参数并生成版本快照")
    @PutMapping("/system")
    public Result<Void> updateSystem(@RequestBody Map<String, Object> body) {
        sysConfigService.setGroup("system", body);
        saveVersion("system", "更新系统参数");
        return Result.success();
    }

    @Operation(summary = "配置版本列表", description = "按分组返回最近 50 条版本快照")
    @GetMapping("/{group}/versions")
    public Result<List<SysConfigVersion>> versions(@PathVariable String group) {
        requireGroup(group);
        return Result.success(sysConfigVersionMapper.selectList(new LambdaQueryWrapper<SysConfigVersion>()
                .eq(SysConfigVersion::getConfigGroup, group)
                .orderByDesc(SysConfigVersion::getId)
                .last("LIMIT " + MAX_VERSIONS)));
    }

    @Operation(summary = "回滚配置版本", description = "将指定版本快照写回当前分组，并生成新的回滚记录")
    @PostMapping("/{group}/versions/{versionId}/rollback")
    public Result<Void> rollback(@PathVariable String group, @PathVariable Long versionId) {
        requireGroup(group);
        SysConfigVersion version = sysConfigVersionMapper.selectById(versionId);
        if (version == null || !group.equals(version.getConfigGroup())) {
            throw new BusinessException(404, "版本不存在");
        }
        Map<String, Object> snapshot = JSONUtil.parseObj(version.getSnapshot());
        sysConfigService.setGroup(group, snapshot);
        saveVersion(group, "回滚到版本 #" + versionId);
        return Result.success();
    }

    private void saveVersion(String group, String summary) {
        SysConfigVersion version = new SysConfigVersion();
        version.setConfigGroup(group);
        version.setSnapshot(JSONUtil.toJsonStr(sysConfigService.getGroup(group)));
        version.setChangeSummary(summary);
        version.setOperator(currentOperator());
        version.setCreateTime(LocalDateTime.now());
        sysConfigVersionMapper.insert(version);
        // 只保留最近 MAX_VERSIONS 条，避免快照无限增长
        List<SysConfigVersion> oldVersions = sysConfigVersionMapper.selectList(
                new LambdaQueryWrapper<SysConfigVersion>()
                        .eq(SysConfigVersion::getConfigGroup, group)
                        .orderByDesc(SysConfigVersion::getId)
                        .last("LIMIT 1000 OFFSET " + MAX_VERSIONS));
        for (SysConfigVersion old : oldVersions) {
            sysConfigVersionMapper.deleteById(old.getId());
        }
    }

    private String currentOperator() {
        Long adminId = SecurityUtil.currentUserId();
        SysAdmin admin = adminId == null ? null : sysAdminMapper.selectById(adminId);
        return admin == null ? "system" : admin.getUsername();
    }

    private void requireGroup(String group) {
        if (!StringUtils.hasText(group) || !ALLOWED_GROUPS.contains(group)) {
            throw new BusinessException(400, "不支持的配置分组: " + group);
        }
    }
}
