package com.marketing.generator.controller.admin;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.marketing.generator.common.Result;
import com.marketing.generator.entity.SysPlatformChannel;
import com.marketing.generator.service.PlatformChannelService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@Tag(name = "平台频道管理")
@SecurityRequirement(name = "Bearer JWT")
@RestController
@RequestMapping("/api/admin/channels")
public class PlatformChannelController {

    private final PlatformChannelService platformChannelService;

    public PlatformChannelController(PlatformChannelService platformChannelService) {
        this.platformChannelService = platformChannelService;
    }

    @Operation(summary = "分页查询频道列表", description = "可按平台筛选分页查询")
    @GetMapping
    public Result<Page<SysPlatformChannel>> page(
            @Parameter(description = "平台") @RequestParam(required = false) String platform,
            @Parameter(description = "页码") @RequestParam(defaultValue = "1") int current,
            @Parameter(description = "每页条数") @RequestParam(defaultValue = "10") int size) {
        return Result.success(platformChannelService.page(platform, current, size));
    }

    @Operation(summary = "查询全部频道", description = "不分页，用于下拉，可按平台筛选")
    @GetMapping("/all")
    public Result<List<SysPlatformChannel>> all(
            @Parameter(description = "平台") @RequestParam(required = false) String platform) {
        return Result.success(platformChannelService.listAll(platform));
    }

    @Operation(summary = "新增频道", description = "新增频道并自动创建 fallback+skill 空模板")
    @PostMapping
    public Result<SysPlatformChannel> create(@RequestBody SysPlatformChannel channel) {
        return Result.success(platformChannelService.create(channel));
    }

    @Operation(summary = "更新频道")
    @PutMapping("/{id}")
    public Result<Void> update(@Parameter(description = "频道ID") @PathVariable Long id,
                               @RequestBody SysPlatformChannel channel) {
        channel.setId(id);
        platformChannelService.update(channel);
        return Result.success();
    }

    @Operation(summary = "删除频道", description = "同步删除 sys_prompt 中对应 channel 的记录")
    @DeleteMapping("/{id}")
    public Result<Void> delete(@Parameter(description = "频道ID") @PathVariable Long id) {
        platformChannelService.delete(id);
        return Result.success();
    }

    @Operation(summary = "切换启用状态", description = "启用/禁用: 1启用 0禁用")
    @PatchMapping("/{id}/status")
    public Result<Void> toggleStatus(@Parameter(description = "频道ID") @PathVariable Long id,
                                     @Parameter(description = "状态: 1启用 0禁用") @RequestParam Integer enabled) {
        platformChannelService.toggleStatus(id, enabled);
        return Result.success();
    }
}
