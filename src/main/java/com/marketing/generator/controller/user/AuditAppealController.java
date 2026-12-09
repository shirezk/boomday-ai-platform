package com.marketing.generator.controller.user;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.marketing.generator.common.Result;
import com.marketing.generator.common.SecurityUtil;
import com.marketing.generator.dto.AuditAppealPageQuery;
import com.marketing.generator.dto.AuditAppealSubmitRequest;
import com.marketing.generator.entity.AuditAppeal;
import com.marketing.generator.service.AuditAppealService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springdoc.core.annotations.ParameterObject;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "审核申诉")
@SecurityRequirement(name = "Bearer JWT")
@RestController
@RequestMapping("/api/audit/appeals")
public class AuditAppealController {

    private final AuditAppealService appealService;

    public AuditAppealController(AuditAppealService appealService) {
        this.appealService = appealService;
    }

    @Operation(summary = "提交申诉", description = "对被判定违规的审核记录发起申诉")
    @PostMapping
    public Result<AuditAppeal> submit(@RequestBody @Valid AuditAppealSubmitRequest request) {
        return Result.success(appealService.submit(SecurityUtil.currentUserId(), request));
    }

    @Operation(summary = "我的申诉列表", description = "分页查询当前用户的申诉记录")
    @GetMapping
    public Result<Page<AuditAppeal>> my(@ParameterObject AuditAppealPageQuery query) {
        return Result.success(appealService.pageMy(query, SecurityUtil.currentUserId()));
    }
}
