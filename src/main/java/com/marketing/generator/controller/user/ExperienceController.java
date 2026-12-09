package com.marketing.generator.controller.user;

import com.marketing.generator.common.Result;
import com.marketing.generator.common.SecurityUtil;
import com.marketing.generator.service.ExperienceModeService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@Tag(name = "体验模式")
@SecurityRequirement(name = "Bearer JWT")
@RestController
@RequestMapping("/api/user/experience")
public class ExperienceController {

    private final ExperienceModeService experienceModeService;

    public ExperienceController(ExperienceModeService experienceModeService) {
        this.experienceModeService = experienceModeService;
    }

    @Operation(summary = "体验模式状态", description = "返回当前运行模式、每日限额与今日用量，供用户端展示")
    @GetMapping("/status")
    public Result<Map<String, Object>> status() {
        return Result.success(experienceModeService.status(SecurityUtil.currentUserId()));
    }
}
