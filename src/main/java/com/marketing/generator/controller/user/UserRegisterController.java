package com.marketing.generator.controller.user;

import com.marketing.generator.common.BusinessException;
import com.marketing.generator.common.Result;
import com.marketing.generator.dto.RegisterDTO;
import com.marketing.generator.service.EmailVerificationService;
import com.marketing.generator.service.SysConfigService;
import com.marketing.generator.service.UserService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@Tag(name = "用户注册")
@SecurityRequirement(name = "Bearer JWT")
@RestController
@RequestMapping("/api/user")
public class UserRegisterController {

    private final UserService userService;
    private final EmailVerificationService emailVerificationService;
    private final SysConfigService sysConfigService;

    public UserRegisterController(UserService userService,
                                    EmailVerificationService emailVerificationService,
                                    SysConfigService sysConfigService) {
        this.userService = userService;
        this.emailVerificationService = emailVerificationService;
        this.sysConfigService = sysConfigService;
    }

    @Operation(summary = "用户注册", description = "邮箱 + 验证码 + 密码注册，注册成功后返回 JWT 令牌")
    @PostMapping("/register")
    public Result<Map<String, Object>> register(@Valid @RequestBody RegisterDTO dto) {
        // 1. 校验注册开关
        boolean registerEnabled = sysConfigService.getBoolean("registerEnabled", true);
        if (!registerEnabled) {
            throw new BusinessException(403, "注册功能已关闭");
        }

        // 2. 校验验证码（如果 emailVerifyRequired=true）
        boolean emailVerifyRequired = sysConfigService.getBoolean("emailVerifyRequired", true);
        if (emailVerifyRequired) {
            boolean verified = emailVerificationService.verify(dto.getEmail(), dto.getCode(), "register");
            if (!verified) {
                throw new BusinessException(400, "验证码错误或已过期");
            }
        }

        // 3. 调用 userService.register
        Map<String, Object> result = userService.register(dto);

        return Result.success(result);
    }

    @Operation(summary = "发送验证码", description = "向指定邮箱发送验证码，purpose 默认 register")
    @PostMapping("/send-code")
    public Result<Void> sendCode(@RequestParam String email,
                                   @RequestParam(defaultValue = "register") String purpose) {
        // 校验注册开关（如果是注册用途）
        if ("register".equals(purpose)) {
            boolean registerEnabled = sysConfigService.getBoolean("registerEnabled", true);
            if (!registerEnabled) {
                throw new BusinessException(403, "注册功能已关闭");
            }
        }
        emailVerificationService.generateAndSend(email, purpose);
        return Result.success(null);
    }
}
