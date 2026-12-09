package com.marketing.generator.controller.user;

import com.marketing.generator.common.Result;
import com.marketing.generator.common.SecurityUtil;
import com.marketing.generator.dto.aitoearn.AuthorizeUrlVO;
import com.marketing.generator.dto.aitoearn.PlatformAccountVO;
import com.marketing.generator.dto.aitoearn.PlatformWithAuthVO;
import com.marketing.generator.entity.AitoEarnPlatformAccount;
import com.marketing.generator.service.PlatformAccountService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.ArrayList;
import java.util.List;

/**
 * C 端平台账号管理
 * <p>
 * 提供 14 个平台的授权 URL 获取、授权状态轮询、列表、删除能力。
 */
@Tag(name = "平台账号管理")
@SecurityRequirement(name = "Bearer JWT")
@RestController
@RequestMapping("/api/user/accounts")
public class PlatformAccountController {

    private final PlatformAccountService platformAccountService;

    public PlatformAccountController(PlatformAccountService platformAccountService) {
        this.platformAccountService = platformAccountService;
    }

    @Operation(summary = "当前用户已授权账号列表")
    @GetMapping
    public Result<List<PlatformAccountVO>> list() {
        Long userId = SecurityUtil.currentUserId();
        List<AitoEarnPlatformAccount> accounts = platformAccountService.listAccounts(userId);
        List<PlatformAccountVO> list = new ArrayList<>(accounts.size());
        for (AitoEarnPlatformAccount acc : accounts) {
            list.add(toVO(acc));
        }
        return Result.success(list);
    }

    @Operation(summary = "获取授权URL")
    @GetMapping("/authorize-url")
    public Result<AuthorizeUrlVO> authorizeUrl(@Parameter(description = "平台代码", required = true)
                                                @RequestParam String platform) {
        Long userId = SecurityUtil.currentUserId();
        return Result.success(platformAccountService.getAuthorizeUrl(platform, userId));
    }

    @Operation(summary = "查询授权状态")
    @GetMapping("/auth-status")
    public Result<PlatformAccountVO> authStatus(@Parameter(description = "平台代码", required = true)
                                                 @RequestParam String platform,
                                                 @Parameter(description = "授权会话ID", required = true)
                                                 @RequestParam String sessionId) {
        Long userId = SecurityUtil.currentUserId();
        AitoEarnPlatformAccount account = platformAccountService.checkAuthStatus(platform, sessionId, userId);
        return Result.success(account != null ? toVO(account) : null);
    }

    @Operation(summary = "删除账号（取消授权）")
    @DeleteMapping("/{id}")
    public Result<Void> delete(@PathVariable Long id) {
        Long userId = SecurityUtil.currentUserId();
        platformAccountService.deleteAccount(id, userId);
        return Result.success();
    }

    @Operation(summary = "平台元数据 + 当前用户授权状态")
    @GetMapping("/platforms")
    public Result<List<PlatformWithAuthVO>> platforms() {
        Long userId = SecurityUtil.currentUserId();
        return Result.success(platformAccountService.listPlatformsWithAuth(userId));
    }

    private PlatformAccountVO toVO(AitoEarnPlatformAccount acc) {
        PlatformAccountVO vo = new PlatformAccountVO();
        vo.setId(acc.getId());
        vo.setPlatform(acc.getPlatform());
        vo.setAitoearnAccountId(acc.getAitoearnAccountId());
        vo.setAccountName(acc.getAccountName());
        vo.setAvatar(acc.getAvatar());
        vo.setStatus(acc.getStatus());
        vo.setExpiresAt(acc.getExpiresAt());
        vo.setAuthorized("active".equalsIgnoreCase(acc.getStatus()) || "expired".equalsIgnoreCase(acc.getStatus()));
        return vo;
    }
}
