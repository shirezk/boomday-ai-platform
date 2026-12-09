package com.marketing.generator.controller.user;

import com.marketing.generator.common.Result;
import com.marketing.generator.common.SecurityUtil;
import com.marketing.generator.dto.UserOverviewVO;
import com.marketing.generator.service.UserOverviewService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "用户工作台")
@SecurityRequirement(name = "Bearer JWT")
@RestController
@RequestMapping("/api/user/dashboard")
public class UserDashboardController {

    private final UserOverviewService userOverviewService;

    public UserDashboardController(UserOverviewService userOverviewService) {
        this.userOverviewService = userOverviewService;
    }

    @Operation(summary = "工作台概览", description = "聚合返回积分余额、本月消耗、任务统计与会员权益摘要")
    @GetMapping("/summary")
    public Result<UserOverviewVO> summary() {
        return Result.success(userOverviewService.summary(SecurityUtil.currentUserId()));
    }
}
