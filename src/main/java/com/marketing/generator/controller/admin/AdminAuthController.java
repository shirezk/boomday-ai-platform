package com.marketing.generator.controller.admin;

import com.marketing.generator.common.BusinessException;
import com.marketing.generator.common.Result;
import com.marketing.generator.common.SecurityUtil;
import com.marketing.generator.dto.AdminInfoVO;
import com.marketing.generator.dto.AdminLoginDTO;
import com.marketing.generator.dto.AdminPasswordChangeDTO;
import com.marketing.generator.dto.AdminTotpUnbindDTO;
import com.marketing.generator.dto.LoginResult;
import com.marketing.generator.dto.TotpBindDTO;
import com.marketing.generator.dto.TotpVerifyDTO;
import com.marketing.generator.security.RateLimit;
import com.marketing.generator.service.AdminService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.LinkedHashMap;
import java.util.Map;

@Tag(name = "管理员认证")
@RestController
@RequestMapping("/api/admin")
public class AdminAuthController {

    private final AdminService adminService;

    public AdminAuthController(AdminService adminService) {
        this.adminService = adminService;
    }

    @Operation(summary = "管理员登录", description = "使用用户名密码登录，校验通过后返回 JWT 令牌或MFA流程标记")
    @RateLimit(name = "admin-login", limit = 10, windowSeconds = 60)
    @PostMapping("/login")
    public Result<LoginResult> login(@RequestBody @Valid AdminLoginDTO dto) {
        return Result.success(adminService.login(dto));
    }

    @Operation(summary = "获取当前管理员信息", description = "依据请求中的 JWT 解析当前登录管理员信息")
    @SecurityRequirement(name = "Bearer JWT")
    @GetMapping("/me")
    public Result<AdminInfoVO> me() {
        return Result.success(adminService.currentAdmin(SecurityUtil.currentUserId()));
    }

    @Operation(summary = "检查TOTP绑定状态", description = "检查当前管理员是否已绑定Google验证器")
    @SecurityRequirement(name = "Bearer JWT")
    @GetMapping("/totp/status")
    public Result<Map<String, Object>> totpStatus() {
        boolean bound = adminService.isTotpBound(SecurityUtil.currentUserId());
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("bound", bound);
        return Result.success(result);
    }

    @Operation(summary = "生成TOTP绑定密钥", description = "生成新的TOTP密钥和二维码(支持JWT或mfaToken认证)")
    @PostMapping("/totp/setup")
    public Result<Map<String, Object>> totpSetup(@RequestBody(required = false) Map<String, String> body) {
        Long adminId = SecurityUtil.currentUserId();
        if (adminId == null && body != null && body.get("mfaToken") != null) {
            return Result.success(adminService.generateTotpSetupByMfaToken(body.get("mfaToken")));
        }
        if (adminId == null) {
            throw new BusinessException(401, "未认证，请登录");
        }
        return Result.success(adminService.generateTotpSetup(adminId));
    }

    @Operation(summary = "确认绑定TOTP", description = "验证Google验证码并保存密钥(已登录状态绑定)")
    @SecurityRequirement(name = "Bearer JWT")
    @PostMapping("/totp/bind")
    public Result<Void> totpBind(@RequestBody @Valid TotpBindDTO dto) {
        adminService.bindTotp(SecurityUtil.currentUserId(), dto.getSecret(), dto.getTotpCode());
        return Result.success();
    }

    @Operation(summary = "登录二次验证TOTP", description = "已绑定TOTP的管理员，登录时用mfaToken+验证码完成二次验证并获取JWT")
    @PostMapping("/totp/verify")
    public Result<LoginResult> totpVerify(@RequestBody @Valid TotpVerifyDTO dto) {
        return Result.success(adminService.verifyTotpLogin(dto.getMfaToken(), dto.getTotpCode()));
    }

    @Operation(summary = "登录时绑定TOTP", description = "未绑定TOTP的管理员，登录时用mfaToken+验证码完成首次绑定并获取JWT")
    @PostMapping("/totp/bind-and-login")
    public Result<LoginResult> totpBindAndLogin(@RequestBody TotpBindDTO dto) {
        return Result.success(adminService.bindAndLogin(dto.getMfaToken(), dto.getSecret(), dto.getTotpCode()));
    }

    @Operation(summary = "敏感操作二次验证", description = "积分调整/会员升级等敏感操作前验证Google验证码")
    @SecurityRequirement(name = "Bearer JWT")
    @PostMapping("/totp/verify-action")
    public Result<Void> verifyAction(@RequestBody Map<String, String> body) {
        adminService.verifyTotpForSensitiveAction(SecurityUtil.currentUserId(), body.get("totpCode"));
        return Result.success();
    }

    @Operation(summary = "修改密码", description = "校验原密码后更新密码，更新成功后旧令牌失效需重新登录")
    @SecurityRequirement(name = "Bearer JWT")
    @PutMapping("/password")
    public Result<Void> changePassword(@RequestBody @Valid AdminPasswordChangeDTO dto) {
        adminService.changePassword(SecurityUtil.currentUserId(), dto);
        return Result.success();
    }

    @Operation(summary = "解绑Google验证器", description = "校验登录密码与当前验证码后解绑 TOTP")
    @SecurityRequirement(name = "Bearer JWT")
    @PostMapping("/totp/unbind")
    public Result<Void> unbindTotp(@RequestBody @Valid AdminTotpUnbindDTO dto) {
        adminService.unbindTotp(SecurityUtil.currentUserId(), dto);
        return Result.success();
    }
}
