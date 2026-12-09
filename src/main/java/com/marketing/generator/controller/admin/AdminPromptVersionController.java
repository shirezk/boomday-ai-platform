package com.marketing.generator.controller.admin;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.marketing.generator.common.BusinessException;
import com.marketing.generator.common.Result;
import com.marketing.generator.common.SecurityUtil;
import com.marketing.generator.entity.SysAdmin;
import com.marketing.generator.entity.SysPrompt;
import com.marketing.generator.entity.SysPromptVersion;
import com.marketing.generator.mapper.SysAdminMapper;
import com.marketing.generator.mapper.SysPromptMapper;
import com.marketing.generator.mapper.SysPromptVersionMapper;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@Tag(name = "提示词版本管理")
@RestController
@RequestMapping("/api/admin/prompts/{promptId}/versions")
@SecurityRequirement(name = "Bearer JWT")
public class AdminPromptVersionController {

    private final SysPromptVersionMapper versionMapper;
    private final SysPromptMapper promptMapper;
    private final SysAdminMapper sysAdminMapper;

    public AdminPromptVersionController(SysPromptVersionMapper versionMapper, SysPromptMapper promptMapper,
                                        SysAdminMapper sysAdminMapper) {
        this.versionMapper = versionMapper;
        this.promptMapper = promptMapper;
        this.sysAdminMapper = sysAdminMapper;
    }

    @Operation(summary = "版本历史列表")
    @GetMapping
    public Result<List<SysPromptVersion>> list(@PathVariable Long promptId) {
        List<SysPromptVersion> versions = versionMapper.selectList(
                new LambdaQueryWrapper<SysPromptVersion>()
                        .eq(SysPromptVersion::getPromptId, promptId)
                        .orderByDesc(SysPromptVersion::getVersionNo));
        return Result.success(versions);
    }

    @Operation(summary = "版本对比")
    @GetMapping("/diff")
    public Result<List<SysPromptVersion>> diff(@PathVariable Long promptId,
                                               @RequestParam Long v1, @RequestParam Long v2) {
        List<SysPromptVersion> versions = versionMapper.selectList(
                new LambdaQueryWrapper<SysPromptVersion>()
                        .eq(SysPromptVersion::getPromptId, promptId)
                        .in(SysPromptVersion::getId, v1, v2)
                        .orderByAsc(SysPromptVersion::getVersionNo));
        return Result.success(versions);
    }

    @Operation(summary = "回滚到指定版本")
    @PostMapping("/{versionId}/rollback")
    public Result<Void> rollback(@PathVariable Long promptId, @PathVariable Long versionId) {
        SysPrompt prompt = promptMapper.selectById(promptId);
        if (prompt == null) {
            throw new BusinessException(404, "提示词不存在");
        }
        SysPromptVersion version = versionMapper.selectById(versionId);
        if (version == null || !version.getPromptId().equals(promptId)) {
            throw new BusinessException(404, "版本不存在");
        }

        SysPromptVersion currentVersion = new SysPromptVersion();
        currentVersion.setPromptId(promptId);
        currentVersion.setContent(prompt.getContent());
        currentVersion.setChangeSummary("回滚前自动保存");
        // 记录真实操作人，避免版本历史中全部显示 system
        Long adminId = SecurityUtil.currentUserId();
        SysAdmin admin = adminId == null ? null : sysAdminMapper.selectById(adminId);
        currentVersion.setOperator(admin == null ? "system" : admin.getUsername());
        Integer maxNo = versionMapper.selectList(new LambdaQueryWrapper<SysPromptVersion>()
                        .eq(SysPromptVersion::getPromptId, promptId)
                        .orderByDesc(SysPromptVersion::getVersionNo).last("LIMIT 1"))
                .stream().findFirst().map(SysPromptVersion::getVersionNo).orElse(0);
        currentVersion.setVersionNo(maxNo + 1);
        versionMapper.insert(currentVersion);

        prompt.setContent(version.getContent());
        promptMapper.updateById(prompt);
        return Result.success();
    }
}
