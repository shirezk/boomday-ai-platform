package com.marketing.generator.service;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.marketing.generator.dto.ChangePasswordDTO;
import com.marketing.generator.dto.LoginResult;
import com.marketing.generator.dto.ProfileUpdateDTO;
import com.marketing.generator.dto.RegisterDTO;
import com.marketing.generator.dto.UserCreateDTO;
import com.marketing.generator.dto.UserInfoVO;
import com.marketing.generator.dto.UserLoginDTO;
import com.marketing.generator.dto.UserPageVO;
import com.marketing.generator.dto.UserUpdateDTO;

import java.util.Map;

public interface UserService {

    Page<UserPageVO> page(long current, long size, String keyword);

    Long create(UserCreateDTO dto);

    void update(Long id, UserUpdateDTO dto);

    void updateStatus(Long id, Integer status);

    void delete(Long id);

    UserPageVO getById(Long id);

    LoginResult login(UserLoginDTO dto);

    LoginResult refresh(String refreshToken);

    UserInfoVO currentUser(Long id);

    /**
     * C 端用户更新个人资料（昵称/邮箱/手机号/头像）。
     */
    UserInfoVO updateProfile(Long userId, ProfileUpdateDTO dto);

    /**
     * C 端用户修改登录密码。
     */
    void changePassword(Long userId, ChangePasswordDTO dto);

    Map<String, Object> register(RegisterDTO dto);

    /**
     * A9 发送找回密码验证码；邮箱不存在时静默忽略，避免账号枚举。
     */
    void requestPasswordReset(String email);

    /**
     * A9 校验邮箱验证码并重置密码。
     */
    void resetPassword(String email, String code, String newPassword);

    /**
     * A9 查询当前用户 MFA 状态。
     */
    Map<String, Object> mfaStatus(Long userId);

    /**
     * A9 生成 MFA 密钥与二维码（此时尚未启用，需调用 enableMfa 确认）。
     */
    Map<String, Object> setupMfa(Long userId);

    /**
     * A9 启用 MFA。
     */
    void enableMfa(Long userId, String code);

    /**
     * A9 关闭 MFA 并清除密钥。
     */
    void disableMfa(Long userId, String code);

    /**
     * A9 MFA 登录二次验证，成功后签发登录令牌。
     */
    LoginResult verifyMfaLogin(String mfaToken, String code);
}
