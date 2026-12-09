package com.marketing.generator.service;

import com.marketing.generator.dto.AdminInfoVO;
import com.marketing.generator.dto.AdminLoginDTO;
import com.marketing.generator.dto.AdminPasswordChangeDTO;
import com.marketing.generator.dto.AdminTotpUnbindDTO;
import com.marketing.generator.dto.LoginResult;

import java.util.Map;

public interface AdminService {

    LoginResult login(AdminLoginDTO dto);

    AdminInfoVO currentAdmin(Long id);

    boolean isTotpBound(Long adminId);

    Map<String, Object> generateTotpSetup(Long adminId);

    Map<String, Object> generateTotpSetupByMfaToken(String mfaToken);

    void bindTotp(Long adminId, String secret, String totpCode);

    LoginResult verifyTotpLogin(String mfaToken, String totpCode);

    LoginResult bindAndLogin(String mfaToken, String secret, String totpCode);

    void verifyTotpForSensitiveAction(Long adminId, String totpCode);

    /**
     * 修改当前管理员密码，成功后旧令牌失效需重新登录
     */
    void changePassword(Long adminId, AdminPasswordChangeDTO dto);

    /**
     * 解绑当前管理员的 Google 验证器，需校验登录密码与当前验证码
     */
    void unbindTotp(Long adminId, AdminTotpUnbindDTO dto);

    /**
     * 敏感操作校验：管理员已绑定 TOTP 时强制校验验证码，未绑定时放行以保持兼容
     */
    void verifySensitiveActionIfBound(Long adminId, String totpCode);
}
