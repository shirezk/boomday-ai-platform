package com.marketing.generator.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.marketing.generator.common.BusinessException;
import com.marketing.generator.dto.ChangePasswordDTO;
import com.marketing.generator.dto.LoginResult;
import com.marketing.generator.dto.ProfileUpdateDTO;
import com.marketing.generator.dto.RegisterDTO;
import com.marketing.generator.dto.UserCreateDTO;
import com.marketing.generator.dto.UserInfoVO;
import com.marketing.generator.dto.UserLoginDTO;
import com.marketing.generator.dto.UserPageVO;
import com.marketing.generator.dto.UserUpdateDTO;
import com.marketing.generator.entity.MembershipCreditGrant;
import com.marketing.generator.entity.SysUser;
import com.marketing.generator.entity.SysUserModel;
import com.marketing.generator.entity.SysUserPermission;
import com.marketing.generator.mapper.MembershipCreditGrantMapper;
import com.marketing.generator.mapper.SysUserMapper;
import com.marketing.generator.mapper.SysUserModelMapper;
import com.marketing.generator.mapper.SysUserPermissionMapper;
import com.marketing.generator.security.JwtUtil;
import com.marketing.generator.security.MfaTokenService;
import com.marketing.generator.security.TotpUtil;
import com.marketing.generator.service.EmailVerificationService;
import com.marketing.generator.service.LoginAttemptService;
import com.marketing.generator.service.NotificationService;
import com.marketing.generator.service.PointsService;
import com.marketing.generator.service.RefreshTokenService;
import com.marketing.generator.service.SysConfigService;
import com.marketing.generator.service.UserService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.Duration;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@Service
public class UserServiceImpl implements UserService {

    private static final Logger log = LoggerFactory.getLogger(UserServiceImpl.class);

    private static final String RESET_PASSWORD_PURPOSE = "reset_password";
    private static final String MFA_ISSUER = "MarketGen";
    private static final String TOKEN_REVOKED_KEY = "auth:token:revoked:";
    private static final Duration TOKEN_REVOKED_TTL = Duration.ofDays(7);

    private final SysUserMapper sysUserMapper;
    private final SysUserPermissionMapper sysUserPermissionMapper;
    private final SysUserModelMapper sysUserModelMapper;
    private final MembershipCreditGrantMapper membershipCreditGrantMapper;
    private final PasswordEncoder passwordEncoder;
    private final JwtUtil jwtUtil;
    private final PointsService pointsService;
    private final SysConfigService sysConfigService;
    private final LoginAttemptService loginAttemptService;
    private final RefreshTokenService refreshTokenService;
    private final EmailVerificationService emailVerificationService;
    private final NotificationService notificationService;
    private final TotpUtil totpUtil;
    private final MfaTokenService mfaTokenService;
    private final StringRedisTemplate stringRedisTemplate;

    public UserServiceImpl(SysUserMapper sysUserMapper,
                           SysUserPermissionMapper sysUserPermissionMapper,
                           SysUserModelMapper sysUserModelMapper,
                           MembershipCreditGrantMapper membershipCreditGrantMapper,
                           PasswordEncoder passwordEncoder,
                           JwtUtil jwtUtil,
                           PointsService pointsService,
                           SysConfigService sysConfigService,
                           LoginAttemptService loginAttemptService,
                           RefreshTokenService refreshTokenService,
                           EmailVerificationService emailVerificationService,
                           NotificationService notificationService,
                           TotpUtil totpUtil,
                           MfaTokenService mfaTokenService,
                           StringRedisTemplate stringRedisTemplate) {
        this.sysUserMapper = sysUserMapper;
        this.sysUserPermissionMapper = sysUserPermissionMapper;
        this.sysUserModelMapper = sysUserModelMapper;
        this.membershipCreditGrantMapper = membershipCreditGrantMapper;
        this.passwordEncoder = passwordEncoder;
        this.jwtUtil = jwtUtil;
        this.pointsService = pointsService;
        this.sysConfigService = sysConfigService;
        this.loginAttemptService = loginAttemptService;
        this.refreshTokenService = refreshTokenService;
        this.emailVerificationService = emailVerificationService;
        this.notificationService = notificationService;
        this.totpUtil = totpUtil;
        this.mfaTokenService = mfaTokenService;
        this.stringRedisTemplate = stringRedisTemplate;
    }

    @Override
    public Page<UserPageVO> page(long current, long size, String keyword) {
        Page<SysUser> userPage = new Page<>(current, size);
        LambdaQueryWrapper<SysUser> wrapper = new LambdaQueryWrapper<>();
        if (StringUtils.hasText(keyword)) {
            wrapper.and(w -> w.like(SysUser::getUsername, keyword)
                    .or().like(SysUser::getNickname, keyword));
        }
        wrapper.orderByDesc(SysUser::getCreateTime);
        sysUserMapper.selectPage(userPage, wrapper);
        Page<UserPageVO> result = new Page<>(userPage.getCurrent(), userPage.getSize(), userPage.getTotal());
        result.setRecords(userPage.getRecords().stream().map(this::toPageVO).collect(Collectors.toList()));
        return result;
    }

    @Override
    public Long create(UserCreateDTO dto) {
        Long count = sysUserMapper.selectCount(new LambdaQueryWrapper<SysUser>()
                .eq(SysUser::getUsername, dto.getUsername()));
        if (count != null && count > 0) {
            throw new BusinessException(400, "用户名已存在");
        }
        SysUser user = new SysUser();
        user.setUsername(dto.getUsername());
        user.setPassword(passwordEncoder.encode(dto.getPassword()));
        user.setNickname(dto.getNickname());
        user.setEmail(dto.getEmail());
        user.setStatus(dto.getStatus() == null ? 1 : dto.getStatus());
        sysUserMapper.insert(user);
        return user.getId();
    }

    @Override
    public void update(Long id, UserUpdateDTO dto) {
        SysUser user = requireUser(id);
        if (dto.getNickname() != null) {
            user.setNickname(dto.getNickname());
        }
        if (dto.getEmail() != null) {
            user.setEmail(dto.getEmail());
        }
        if (dto.getStatus() != null) {
            user.setStatus(dto.getStatus());
        }
        if (StringUtils.hasText(dto.getPassword())) {
            user.setPassword(passwordEncoder.encode(dto.getPassword()));
        }
        if (dto.getExperienceUnlimited() != null) {
            user.setExperienceUnlimited(dto.getExperienceUnlimited());
        }
        sysUserMapper.updateById(user);
    }

    @Override
    public void updateStatus(Long id, Integer status) {
        SysUser user = requireUser(id);
        user.setStatus(status);
        sysUserMapper.updateById(user);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void delete(Long id) {
        requireUser(id);
        // 清理用户维度的授权与会员发放记录，避免删除后残留孤儿数据
        sysUserPermissionMapper.delete(new LambdaQueryWrapper<SysUserPermission>()
                .eq(SysUserPermission::getUserId, id));
        sysUserModelMapper.delete(new LambdaQueryWrapper<SysUserModel>()
                .eq(SysUserModel::getUserId, id));
        membershipCreditGrantMapper.delete(new LambdaQueryWrapper<MembershipCreditGrant>()
                .eq(MembershipCreditGrant::getUserId, id));
        revokeUserTokens(id);
        sysUserMapper.deleteById(id);
    }

    @Override
    public UserPageVO getById(Long id) {
        return toPageVO(requireUser(id));
    }

    @Override
    public LoginResult login(UserLoginDTO dto) {
        String account = dto.getUsername();
        loginAttemptService.assertNotLocked("user", account);
        // 支持用户名或邮箱登录：先按用户名查，查不到且形似邮箱时再按邮箱查
        SysUser user = sysUserMapper.selectOne(new LambdaQueryWrapper<SysUser>()
                .eq(SysUser::getUsername, account)
                .last("LIMIT 1"));
        if (user == null && StringUtils.hasText(account) && account.contains("@")) {
            user = sysUserMapper.selectOne(new LambdaQueryWrapper<SysUser>()
                    .eq(SysUser::getEmail, account)
                    .last("LIMIT 1"));
        }
        if (user == null) {
            loginAttemptService.onFailure("user", account);
            throw new BusinessException(401, "用户名/邮箱或密码错误");
        }
        if (user.getStatus() == null || user.getStatus() != 1) {
            throw new BusinessException(403, "账号已禁用");
        }
        if (!passwordEncoder.matches(dto.getPassword(), user.getPassword())) {
            loginAttemptService.onFailure("user", account);
            throw new BusinessException(401, "用户名/邮箱或密码错误");
        }
        loginAttemptService.onSuccess("user", account);

        // A9 可选 MFA：仅对主动启用的用户生效，未启用的登录流程保持不变
        if (isMfaEnabled(user)) {
            if (!StringUtils.hasText(dto.getTotpCode())) {
                LoginResult mfaResult = new LoginResult();
                mfaResult.setUserId(user.getId());
                mfaResult.setUsername(user.getUsername());
                mfaResult.setNickname(user.getNickname());
                mfaResult.setRole("USER");
                mfaResult.setMfaRequired(true);
                mfaResult.setTotpBindRequired(false);
                mfaResult.setMfaToken(mfaTokenService.issue(user.getId()));
                return mfaResult;
            }
            if (!totpUtil.verify(user.getMfaSecret(), dto.getTotpCode().trim())) {
                loginAttemptService.onFailure("user", dto.getUsername());
                throw new BusinessException(400, "动态验证码错误");
            }
        }
        return issueLoginResult(user);
    }

    @Override
    public LoginResult refresh(String refreshToken) {
        Long userId = refreshTokenService.consume(refreshToken);
        SysUser user = sysUserMapper.selectById(userId);
        if (user == null) {
            throw new BusinessException(401, "用户不存在");
        }
        if (user.getStatus() == null || user.getStatus() != 1) {
            throw new BusinessException(403, "账号已禁用");
        }
        return issueLoginResult(user);
    }

    private LoginResult issueLoginResult(SysUser user) {
        List<String> codes = sysUserPermissionMapper.selectPermissionCodesByUserId(user.getId());
        String token = jwtUtil.generate(user.getId(), "USER", codes);
        LoginResult result = LoginResult.from(token, user.getId(), user.getUsername(), user.getNickname(), "USER");
        result.setPermissions(codes);
        result.setRefreshToken(refreshTokenService.issue(user.getId()));
        return result;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Map<String, Object> register(RegisterDTO dto) {
        // 1. 校验邮箱唯一性
        Long emailCount = sysUserMapper.selectCount(new LambdaQueryWrapper<SysUser>()
                .eq(SysUser::getEmail, dto.getEmail()));
        if (emailCount != null && emailCount > 0) {
            throw new BusinessException(409, "该邮箱已注册");
        }

        // 2. 构建 SysUser
        SysUser user = new SysUser();
        user.setUsername(dto.getEmail());
        user.setPassword(passwordEncoder.encode(dto.getPassword()));
        user.setEmail(dto.getEmail());
        user.setNickname(StringUtils.hasText(dto.getNickname())
                ? dto.getNickname()
                : dto.getEmail().split("@", 2)[0]);
        user.setStatus(1);
        user.setMembershipLevel(1);
        user.setPoints(0);

        // 3. 插入 sys_user
        sysUserMapper.insert(user);

        // 4. 赠送积分
        int giftPoints = sysConfigService.getInt("register.gift_points", 100);
        if (giftPoints > 0) {
            pointsService.recharge(user.getId(), giftPoints, "新用户注册赠送", null, "register");
        }

        // 5. 查询权限码（UNION 查询会自动包含 free 等级 membership_permission）
        List<String> perms = sysUserPermissionMapper.selectPermissionCodesByUserId(user.getId());

        // 6. 生成 JWT
        String token = jwtUtil.generate(user.getId(), "USER", perms);

        // 7. 返回结果
        Map<String, Object> result = new HashMap<>();
        result.put("token", token);
        result.put("userId", user.getId());
        result.put("username", user.getUsername());
        result.put("nickname", user.getNickname());
        return result;
    }

    @Override
    public UserInfoVO currentUser(Long id) {
        SysUser user = requireUser(id);
        UserInfoVO vo = new UserInfoVO();
        vo.setId(user.getId());
        vo.setUsername(user.getUsername());
        vo.setNickname(user.getNickname());
        vo.setEmail(user.getEmail());
        vo.setPhone(user.getPhone());
        vo.setAvatar(user.getAvatar());
        vo.setCreateTime(user.getCreateTime());
        vo.setStatus(user.getStatus());
        vo.setMembershipLevel(user.getMembershipLevel() == null ? 1 : user.getMembershipLevel());
        vo.setPermissions(sysUserPermissionMapper.selectPermissionCodesByUserId(user.getId()));
        return vo;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public UserInfoVO updateProfile(Long userId, ProfileUpdateDTO dto) {
        SysUser user = requireUser(userId);
        if (dto.getEmail() != null && !dto.getEmail().isBlank()) {
            String email = dto.getEmail().trim();
            if (!email.equals(user.getEmail())) {
                Long count = sysUserMapper.selectCount(new LambdaQueryWrapper<SysUser>()
                        .eq(SysUser::getEmail, email)
                        .ne(SysUser::getId, userId));
                if (count != null && count > 0) {
                    throw new BusinessException(409, "该邮箱已被使用");
                }
                user.setEmail(email);
            }
        }
        if (dto.getPhone() != null) {
            // 手机号选填：允许提交空串清空，填写时再校验格式
            String phone = dto.getPhone().trim();
            if (!phone.isEmpty() && !phone.matches("^1[3-9]\\d{9}$")) {
                throw new BusinessException(400, "手机号格式不正确");
            }
            user.setPhone(phone);
        }
        if (dto.getNickname() != null && !dto.getNickname().isBlank()) {
            user.setNickname(dto.getNickname().trim());
        }
        if (dto.getAvatar() != null) {
            user.setAvatar(dto.getAvatar());
        }
        sysUserMapper.updateById(user);
        return currentUser(userId);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void changePassword(Long userId, ChangePasswordDTO dto) {
        if (dto.getOldPassword() == null || dto.getOldPassword().isBlank()
                || dto.getNewPassword() == null || dto.getNewPassword().isBlank()) {
            throw new BusinessException(400, "原密码和新密码不能为空");
        }
        if (dto.getNewPassword().length() < 8 || dto.getNewPassword().length() > 32) {
            throw new BusinessException(400, "新密码长度需为 8-32 位");
        }
        SysUser user = requireUser(userId);
        if (!passwordEncoder.matches(dto.getOldPassword(), user.getPassword())) {
            throw new BusinessException(400, "原密码不正确");
        }
        SysUser update = new SysUser();
        update.setId(userId);
        update.setPassword(passwordEncoder.encode(dto.getNewPassword()));
        sysUserMapper.updateById(update);
        // 改密后使该用户所有旧令牌失效，强制重新登录
        revokeUserTokens(userId);
    }

    private void revokeUserTokens(Long userId) {
        try {
            // 按秒向下取整，与新令牌 iat（秒级）对齐
            long revokedBefore = System.currentTimeMillis() / 1000 * 1000;
            stringRedisTemplate.opsForValue().set(
                    TOKEN_REVOKED_KEY + userId,
                    String.valueOf(revokedBefore),
                    TOKEN_REVOKED_TTL);
        } catch (Exception e) {
            log.warn("写入令牌失效标记失败(已忽略), userId={}", userId, e);
        }
    }

    @Override
    public void requestPasswordReset(String email) {
        if (!StringUtils.hasText(email)) {
            throw new BusinessException(400, "邮箱不能为空");
        }
        String normalized = email.trim();
        SysUser user = sysUserMapper.selectOne(new LambdaQueryWrapper<SysUser>()
                .eq(SysUser::getEmail, normalized)
                .last("limit 1"));
        if (user == null) {
            // 防账号枚举：邮箱不存在时静默返回，不发送验证码
            log.info("找回密码请求的邮箱未注册，已静默忽略: {}", normalized);
            return;
        }
        try {
            emailVerificationService.generateAndSend(normalized, RESET_PASSWORD_PURPOSE);
        } catch (BusinessException e) {
            throw e;
        } catch (Exception e) {
            log.error("找回密码验证码发送失败, email={}", normalized, e);
            throw new BusinessException(500, "验证码发送失败，请稍后重试");
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void resetPassword(String email, String code, String newPassword) {
        String normalized = email == null ? "" : email.trim();
        if (!emailVerificationService.verify(normalized, code, RESET_PASSWORD_PURPOSE)) {
            throw new BusinessException(400, "验证码错误或已过期");
        }
        SysUser user = sysUserMapper.selectOne(new LambdaQueryWrapper<SysUser>()
                .eq(SysUser::getEmail, normalized)
                .last("limit 1"));
        if (user == null) {
            throw new BusinessException(404, "账号不存在");
        }
        SysUser update = new SysUser();
        update.setId(user.getId());
        update.setPassword(passwordEncoder.encode(newPassword));
        sysUserMapper.updateById(update);
        // 重置密码后同样使旧令牌失效
        revokeUserTokens(user.getId());
        // 重置成功后解除登录失败锁定，并通知用户
        loginAttemptService.onSuccess("user", user.getUsername());
        notificationService.notify(user.getId(), "security", "密码已重置",
                "您的账号密码已通过邮箱验证重置，如非本人操作请立即联系客服。", true);
    }

    @Override
    public Map<String, Object> mfaStatus(Long userId) {
        SysUser user = requireUser(userId);
        Map<String, Object> result = new HashMap<>();
        boolean enabled = isMfaEnabled(user);
        result.put("enabled", enabled);
        result.put("pending", !enabled && StringUtils.hasText(user.getMfaSecret()));
        return result;
    }

    @Override
    public Map<String, Object> setupMfa(Long userId) {
        SysUser user = requireUser(userId);
        if (isMfaEnabled(user)) {
            throw new BusinessException(400, "MFA 已启用，请先关闭后再重新绑定");
        }
        String secret = totpUtil.generateSecret();
        SysUser update = new SysUser();
        update.setId(userId);
        update.setMfaSecret(secret);
        update.setMfaEnabled(0);
        sysUserMapper.updateById(update);

        Map<String, Object> result = new HashMap<>();
        result.put("secret", secret);
        result.put("otpauthUrl", totpUtil.getOtpAuthUrl(secret, MFA_ISSUER, user.getUsername()));
        result.put("qrCodeDataUrl", totpUtil.generateQrCodeDataUrl(secret, MFA_ISSUER, user.getUsername()));
        return result;
    }

    @Override
    public void enableMfa(Long userId, String code) {
        SysUser user = requireUser(userId);
        if (isMfaEnabled(user)) {
            throw new BusinessException(400, "MFA 已启用");
        }
        if (!StringUtils.hasText(user.getMfaSecret())) {
            throw new BusinessException(400, "请先生成 MFA 密钥");
        }
        if (!totpUtil.verify(user.getMfaSecret(), code)) {
            throw new BusinessException(400, "动态验证码错误");
        }
        SysUser update = new SysUser();
        update.setId(userId);
        update.setMfaEnabled(1);
        sysUserMapper.updateById(update);
    }

    @Override
    public void disableMfa(Long userId, String code) {
        SysUser user = requireUser(userId);
        if (!isMfaEnabled(user)) {
            throw new BusinessException(400, "MFA 未启用");
        }
        if (!totpUtil.verify(user.getMfaSecret(), code)) {
            throw new BusinessException(400, "动态验证码错误");
        }
        // updateById 会忽略 null，这里用空串显式清除密钥
        SysUser update = new SysUser();
        update.setId(userId);
        update.setMfaEnabled(0);
        update.setMfaSecret("");
        sysUserMapper.updateById(update);
    }

    @Override
    public LoginResult verifyMfaLogin(String mfaToken, String code) {
        Long userId = mfaTokenService.validate(mfaToken);
        if (userId == null) {
            throw new BusinessException(401, "MFA 令牌已过期，请重新登录");
        }
        SysUser user = requireUser(userId);
        if (!isMfaEnabled(user)) {
            throw new BusinessException(400, "该账号未启用 MFA");
        }
        if (!totpUtil.verify(user.getMfaSecret(), code)) {
            throw new BusinessException(400, "动态验证码错误");
        }
        mfaTokenService.revoke(mfaToken);
        return issueLoginResult(user);
    }

    private boolean isMfaEnabled(SysUser user) {
        return user.getMfaEnabled() != null && user.getMfaEnabled() == 1;
    }

    private SysUser requireUser(Long id) {
        SysUser user = sysUserMapper.selectById(id);
        if (user == null) {
            throw new BusinessException(404, "用户不存在");
        }
        return user;
    }

    private UserPageVO toPageVO(SysUser user) {
        UserPageVO vo = new UserPageVO();
        vo.setId(user.getId());
        vo.setUsername(user.getUsername());
        vo.setNickname(user.getNickname());
        vo.setEmail(user.getEmail());
        vo.setStatus(user.getStatus());
        vo.setPoints(user.getPoints());
        vo.setMembershipLevel(user.getMembershipLevel());
        vo.setMembershipExpire(user.getMembershipExpire());
        vo.setExperienceUnlimited(user.getExperienceUnlimited());
        vo.setCreateTime(user.getCreateTime());
        return vo;
    }
}
