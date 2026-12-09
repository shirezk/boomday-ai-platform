package com.marketing.generator.controller.user;

import com.marketing.generator.common.BusinessException;
import com.marketing.generator.common.Result;
import com.marketing.generator.common.SecurityUtil;
import com.marketing.generator.dto.ChangePasswordDTO;
import com.marketing.generator.dto.ForgotPasswordRequest;
import com.marketing.generator.dto.LoginResult;
import com.marketing.generator.dto.MfaCodeRequest;
import com.marketing.generator.dto.MfaVerifyRequest;
import com.marketing.generator.dto.ProfileUpdateDTO;
import com.marketing.generator.dto.RefreshTokenDTO;
import com.marketing.generator.dto.ResetPasswordRequest;
import com.marketing.generator.dto.StoredObject;
import com.marketing.generator.dto.UserInfoVO;
import com.marketing.generator.dto.UserLoginDTO;
import com.marketing.generator.security.RateLimit;
import com.marketing.generator.service.StorageService;
import com.marketing.generator.service.UserLoginLogService;
import com.marketing.generator.service.UserService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.io.InputStream;
import java.util.Map;

@Tag(name = "用户端认证")
@RestController
@RequestMapping("/api/user")
public class UserAuthController {

    private final UserService userService;
    private final StorageService storageService;
    private final UserLoginLogService userLoginLogService;

    public UserAuthController(UserService userService, StorageService storageService,
                              UserLoginLogService userLoginLogService) {
        this.userService = userService;
        this.storageService = storageService;
        this.userLoginLogService = userLoginLogService;
    }

    @Operation(summary = "用户登录", description = "C端用户使用用户名密码登录，校验通过后返回 JWT 令牌")
    @RateLimit(name = "user-login", limit = 10, windowSeconds = 60)
    @PostMapping("/login")
    public Result<LoginResult> login(@RequestBody @Valid UserLoginDTO dto) {
        try {
            LoginResult result = userService.login(dto);
            userLoginLogService.record(result.getUserId(), result.getUsername(), true, "登录成功");
            return Result.success(result);
        } catch (RuntimeException e) {
            userLoginLogService.record(null, dto.getUsername(), false, e.getMessage());
            throw e;
        }
    }

    @Operation(summary = "刷新登录令牌", description = "使用一次性 refreshToken 换取新的 access token 与 refreshToken")
    @RateLimit(name = "user-refresh", limit = 30, windowSeconds = 60)
    @PostMapping("/refresh")
    public Result<LoginResult> refresh(@RequestBody @Valid RefreshTokenDTO dto) {
        return Result.success(userService.refresh(dto.getRefreshToken()));
    }

    @Operation(summary = "获取当前用户信息", description = "依据请求中的 JWT 解析当前登录用户信息，含权限编码列表")
    @SecurityRequirement(name = "Bearer JWT")
    @GetMapping("/me")
    public Result<UserInfoVO> me() {
        return Result.success(userService.currentUser(SecurityUtil.currentUserId()));
    }

    @Operation(summary = "更新个人资料", description = "更新当前登录用户的昵称、邮箱、手机号与头像")
    @SecurityRequirement(name = "Bearer JWT")
    @PutMapping("/profile")
    public Result<UserInfoVO> updateProfile(@RequestBody ProfileUpdateDTO dto) {
        return Result.success(userService.updateProfile(requireUserId(), dto));
    }

    @Operation(summary = "修改登录密码", description = "校验原密码后更新为新密码")
    @SecurityRequirement(name = "Bearer JWT")
    @PostMapping("/change-password")
    public Result<Void> changePassword(@RequestBody ChangePasswordDTO dto) {
        userService.changePassword(requireUserId(), dto);
        return Result.success();
    }

    @Operation(summary = "上传用户头像", description = "接收图片文件并返回可访问的头像 URL")
    @SecurityRequirement(name = "Bearer JWT")
    @PostMapping("/avatar")
    public Result<String> uploadAvatar(@RequestParam("file") MultipartFile file) {
        Long userId = requireUserId();
        if (file == null || file.isEmpty()) {
            throw new BusinessException(400, "请选择头像文件");
        }
        if (file.getSize() > 5 * 1024 * 1024) {
            throw new BusinessException(400, "头像大小不能超过 5MB");
        }
        String contentType = file.getContentType();
        if (contentType == null || !contentType.matches("image/(jpeg|jpg|png|gif|webp)")) {
            throw new BusinessException(400, "仅支持 jpg/jpeg/png/gif/webp 格式图片");
        }
        try (InputStream in = file.getInputStream()) {
            StoredObject stored = storageService.store(in, file.getOriginalFilename(),
                    contentType, "avatars/" + userId, file.getSize());
            return Result.success(stored.getUrl());
        } catch (Exception e) {
            throw new BusinessException(500, "头像上传失败: " + e.getMessage());
        }
    }

    private Long requireUserId() {
        Long userId = SecurityUtil.currentUserId();
        if (userId == null) {
            throw new BusinessException(401, "请先登录");
        }
        return userId;
    }

    @Operation(summary = "A9 发送找回密码验证码", description = "邮箱已注册时发送重置验证码；未注册时静默返回，避免账号枚举")
    @RateLimit(name = "user-forgot-password", limit = 5, windowSeconds = 60)
    @PostMapping("/forgot-password")
    public Result<Void> forgotPassword(@RequestBody @Valid ForgotPasswordRequest request) {
        userService.requestPasswordReset(request.getEmail());
        return Result.success();
    }

    @Operation(summary = "A9 重置密码", description = "校验邮箱验证码后重置密码，并解除登录失败锁定")
    @RateLimit(name = "user-reset-password", limit = 10, windowSeconds = 60)
    @PostMapping("/reset-password")
    public Result<Void> resetPassword(@RequestBody @Valid ResetPasswordRequest request) {
        userService.resetPassword(request.getEmail(), request.getCode(), request.getNewPassword());
        return Result.success();
    }

    @Operation(summary = "A9 MFA 登录二次验证", description = "使用登录返回的 mfaToken + TOTP 验证码换取正式令牌")
    @RateLimit(name = "user-mfa-verify", limit = 20, windowSeconds = 60)
    @PostMapping("/mfa/verify")
    public Result<LoginResult> verifyMfa(@RequestBody @Valid MfaVerifyRequest request) {
        LoginResult result = userService.verifyMfaLogin(request.getMfaToken(), request.getCode());
        userLoginLogService.record(result.getUserId(), result.getUsername(), true, "MFA 验证登录成功");
        return Result.success(result);
    }

    @Operation(summary = "A9 查询 MFA 状态")
    @SecurityRequirement(name = "Bearer JWT")
    @GetMapping("/mfa/status")
    public Result<Map<String, Object>> mfaStatus() {
        return Result.success(userService.mfaStatus(SecurityUtil.currentUserId()));
    }

    @Operation(summary = "A9 生成 MFA 密钥与二维码", description = "生成后需调用 enable 并传入验证码确认才正式启用")
    @SecurityRequirement(name = "Bearer JWT")
    @PostMapping("/mfa/setup")
    public Result<Map<String, Object>> mfaSetup() {
        return Result.success(userService.setupMfa(SecurityUtil.currentUserId()));
    }

    @Operation(summary = "A9 启用 MFA")
    @SecurityRequirement(name = "Bearer JWT")
    @PostMapping("/mfa/enable")
    public Result<Void> mfaEnable(@RequestBody @Valid MfaCodeRequest request) {
        userService.enableMfa(SecurityUtil.currentUserId(), request.getCode());
        return Result.success();
    }

    @Operation(summary = "A9 关闭 MFA")
    @SecurityRequirement(name = "Bearer JWT")
    @PostMapping("/mfa/disable")
    public Result<Void> mfaDisable(@RequestBody @Valid MfaCodeRequest request) {
        userService.disableMfa(SecurityUtil.currentUserId(), request.getCode());
        return Result.success();
    }
}
