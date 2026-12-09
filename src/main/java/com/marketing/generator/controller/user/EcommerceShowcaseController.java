package com.marketing.generator.controller.user;

import com.marketing.generator.common.BusinessException;
import com.marketing.generator.common.Result;
import com.marketing.generator.common.SecurityUtil;
import com.marketing.generator.security.ExperienceQuota;
import com.marketing.generator.service.EcommerceShowcaseService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@Tag(name = "电商示例图")
@SecurityRequirement(name = "Bearer JWT")
@RestController
@RequestMapping("/api/ecommerce/showcase")
public class EcommerceShowcaseController {

    private final EcommerceShowcaseService showcaseService;

    public EcommerceShowcaseController(EcommerceShowcaseService showcaseService) {
        this.showcaseService = showcaseService;
    }

    @Operation(summary = "获取电商功能示例图",
            description = "返回效果示意与创作案例图片；缺失时自动使用已配置图片模型异步生成")
    @GetMapping
    public Result<Map<String, Object>> getShowcase(
            @Parameter(description = "场景编码") @RequestParam String scene) {
        if (SecurityUtil.currentUserId() == null) {
            throw new BusinessException(401, "未登录");
        }
        return Result.success(showcaseService.getShowcase(scene));
    }

    @Operation(summary = "重试生成电商示例图", description = "清除失败状态并立即使用已配置图片模型重新生成")
    @PostMapping("/retry")
    @ExperienceQuota("image")
    public Result<Map<String, Object>> retry(
            @Parameter(description = "场景编码") @RequestParam String scene) {
        if (SecurityUtil.currentUserId() == null) {
            throw new BusinessException(401, "未登录");
        }
        return Result.success(showcaseService.retry(scene));
    }
}
