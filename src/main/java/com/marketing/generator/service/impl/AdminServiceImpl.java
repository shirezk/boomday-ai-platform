package com.marketing.generator.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.marketing.generator.common.BusinessException;
import com.marketing.generator.dto.AdminInfoVO;
import com.marketing.generator.dto.AdminLoginDTO;
import com.marketing.generator.dto.AdminPasswordChangeDTO;
import com.marketing.generator.dto.AdminTotpUnbindDTO;
import com.marketing.generator.dto.LoginResult;
import com.marketing.generator.entity.SysAdmin;
import com.marketing.generator.entity.SysAdminRole;
import com.marketing.generator.entity.SysPermission;
import com.marketing.generator.entity.SysRolePermission;
import com.marketing.generator.mapper.SysAdminMapper;
import com.marketing.generator.mapper.SysAdminRoleMapper;
import com.marketing.generator.mapper.SysPermissionMapper;
import com.marketing.generator.mapper.SysRolePermissionMapper;
import com.marketing.generator.security.JwtUtil;
import com.marketing.generator.security.MfaTokenService;
import com.marketing.generator.security.TotpUtil;
import com.marketing.generator.service.AdminService;
import com.marketing.generator.service.LoginAttemptService;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@Service
public class AdminServiceImpl implements AdminService {

    private final SysAdminMapper sysAdminMapper;
    private final PasswordEncoder passwordEncoder;
    private final JwtUtil jwtUtil;
    private final SysAdminRoleMapper sysAdminRoleMapper;
    private final SysRolePermissionMapper sysRolePermissionMapper;
    private final SysPermissionMapper sysPermissionMapper;
    private final TotpUtil totpUtil;
    private final MfaTokenService mfaTokenService;
    private final LoginAttemptService loginAttemptService;
    private final StringRedisTemplate stringRedisTemplate;

    private static final String TOKEN_REVOKED_KEY = "auth:token:revoked:";
    private static final Duration TOKEN_REVOKED_TTL = Duration.ofDays(7);

    public AdminServiceImpl(SysAdminMapper sysAdminMapper, PasswordEncoder passwordEncoder, JwtUtil jwtUtil,
                            SysAdminRoleMapper sysAdminRoleMapper,
                            SysRolePermissionMapper sysRolePermissionMapper,
                            SysPermissionMapper sysPermissionMapper,
                            TotpUtil totpUtil, MfaTokenService mfaTokenService,
                            LoginAttemptService loginAttemptService,
                            StringRedisTemplate stringRedisTemplate) {
        this.sysAdminMapper = sysAdminMapper;
        this.passwordEncoder = passwordEncoder;
        this.jwtUtil = jwtUtil;
        this.sysAdminRoleMapper = sysAdminRoleMapper;
        this.sysRolePermissionMapper = sysRolePermissionMapper;
        this.sysPermissionMapper = sysPermissionMapper;
        this.totpUtil = totpUtil;
        this.mfaTokenService = mfaTokenService;
        this.loginAttemptService = loginAttemptService;
        this.stringRedisTemplate = stringRedisTemplate;
    }

    @Override
    public LoginResult login(AdminLoginDTO dto) {
        loginAttemptService.assertNotLocked("admin", dto.getUsername());
        SysAdmin admin = sysAdminMapper.selectOne(new LambdaQueryWrapper<SysAdmin>()
                .eq(SysAdmin::getUsername, dto.getUsername()));
        if (admin == null) {
            loginAttemptService.onFailure("admin", dto.getUsername());
            throw new BusinessException(401, "用户名或密码错误");
        }
        if (admin.getStatus() == null || admin.getStatus() != 1) {
            throw new BusinessException(403, "账号已禁用");
        }
        if (!passwordEncoder.matches(dto.getPassword(), admin.getPassword())) {
            loginAttemptService.onFailure("admin", dto.getUsername());
            throw new BusinessException(401, "用户名或密码错误");
        }
        loginAttemptService.onSuccess("admin", dto.getUsername());
        boolean totpBound = admin.getTotpSecret() != null && !admin.getTotpSecret().isBlank();
        if (!totpBound) {
            LoginResult result = new LoginResult();
            result.setUserId(admin.getId());
            result.setUsername(admin.getUsername());
            result.setNickname(admin.getNickname());
            result.setRole("ADMIN");
            result.setMfaRequired(false);
            result.setTotpBindRequired(true);
            result.setMfaToken(mfaTokenService.issue(admin.getId()));
            return result;
        }
        if (dto.getTotpCode() == null || dto.getTotpCode().isBlank()) {
            LoginResult result = new LoginResult();
            result.setUserId(admin.getId());
            result.setUsername(admin.getUsername());
            result.setNickname(admin.getNickname());
            result.setRole("ADMIN");
            result.setMfaRequired(true);
            result.setTotpBindRequired(false);
            result.setMfaToken(mfaTokenService.issue(admin.getId()));
            return result;
        }
        if (!totpUtil.verify(admin.getTotpSecret(), dto.getTotpCode().trim())) {
            throw new BusinessException(400, "Google验证码错误");
        }
        return issueLoginResult(admin);
    }

    @Override
    public AdminInfoVO currentAdmin(Long id) {
        SysAdmin admin = sysAdminMapper.selectById(id);
        if (admin == null) {
            throw new BusinessException(404, "管理员不存在");
        }
        AdminInfoVO vo = new AdminInfoVO();
        vo.setId(admin.getId());
        vo.setUsername(admin.getUsername());
        vo.setNickname(admin.getNickname());
        vo.setStatus(admin.getStatus());
        vo.setPermissions(loadAdminPermissions(id));
        return vo;
    }

    @Override
    public boolean isTotpBound(Long adminId) {
        SysAdmin admin = sysAdminMapper.selectById(adminId);
        return admin != null && admin.getTotpSecret() != null && !admin.getTotpSecret().isBlank();
    }

    @Override
    public Map<String, Object> generateTotpSetup(Long adminId) {
        if (isTotpBound(adminId)) {
            throw new BusinessException(400, "已绑定Google验证器，无需重复绑定");
        }
        SysAdmin admin = sysAdminMapper.selectById(adminId);
        String secret = totpUtil.generateSecret();
        String qrUrl = totpUtil.generateQrCodeDataUrl(secret, "BoomDay Admin", admin.getUsername());
        String otpAuthUrl = totpUtil.getOtpAuthUrl(secret, "BoomDay Admin", admin.getUsername());
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("secret", secret);
        result.put("qrCode", qrUrl);
        result.put("otpAuthUrl", otpAuthUrl);
        return result;
    }

    @Override
    public Map<String, Object> generateTotpSetupByMfaToken(String mfaToken) {
        Long adminId = mfaTokenService.validate(mfaToken);
        if (adminId == null) {
            throw new BusinessException(401, "MFA令牌无效或已过期，请重新登录");
        }
        return generateTotpSetup(adminId);
    }

    @Override
    public void bindTotp(Long adminId, String secret, String totpCode) {
        if (secret == null || secret.isBlank()) {
            throw new BusinessException(400, "请先生成绑定密钥");
        }
        if (totpCode == null || totpCode.isBlank()) {
            throw new BusinessException(400, "请输入Google验证码");
        }
        if (isTotpBound(adminId)) {
            throw new BusinessException(400, "已绑定Google验证器，无需重复绑定");
        }
        if (!totpUtil.verify(secret, totpCode.trim())) {
            throw new BusinessException(400, "Google验证码错误");
        }
        SysAdmin admin = sysAdminMapper.selectById(adminId);
        admin.setTotpSecret(secret);
        sysAdminMapper.updateById(admin);
    }

    @Override
    public LoginResult verifyTotpLogin(String mfaToken, String totpCode) {
        Long adminId = mfaTokenService.validate(mfaToken);
        if (adminId == null) {
            throw new BusinessException(401, "MFA令牌无效或已过期，请重新登录");
        }
        SysAdmin admin = sysAdminMapper.selectById(adminId);
        if (admin == null || admin.getTotpSecret() == null || admin.getTotpSecret().isBlank()) {
            throw new BusinessException(400, "未绑定Google验证器，请先绑定");
        }
        if (totpCode == null || totpCode.isBlank() || !totpUtil.verify(admin.getTotpSecret(), totpCode.trim())) {
            throw new BusinessException(400, "Google验证码错误");
        }
        mfaTokenService.revoke(mfaToken);
        return issueLoginResult(admin);
    }

    @Override
    public LoginResult bindAndLogin(String mfaToken, String secret, String totpCode) {
        Long adminId = mfaTokenService.validate(mfaToken);
        if (adminId == null) {
            throw new BusinessException(401, "MFA令牌无效或已过期，请重新登录");
        }
        SysAdmin admin = sysAdminMapper.selectById(adminId);
        if (admin == null) {
            throw new BusinessException(404, "管理员不存在");
        }
        if (admin.getTotpSecret() != null && !admin.getTotpSecret().isBlank()) {
            throw new BusinessException(400, "已绑定Google验证器，请使用验证码登录");
        }
        if (secret == null || secret.isBlank()) {
            throw new BusinessException(400, "请先生成绑定密钥");
        }
        if (totpCode == null || totpCode.isBlank() || !totpUtil.verify(secret, totpCode.trim())) {
            throw new BusinessException(400, "Google验证码错误");
        }
        admin.setTotpSecret(secret);
        sysAdminMapper.updateById(admin);
        mfaTokenService.revoke(mfaToken);
        return issueLoginResult(admin);
    }

    @Override
    public void verifyTotpForSensitiveAction(Long adminId, String totpCode) {
        if (totpCode == null || totpCode.isBlank()) {
            throw new BusinessException(400, "请输入Google验证码");
        }
        SysAdmin admin = sysAdminMapper.selectById(adminId);
        if (admin == null || admin.getTotpSecret() == null || admin.getTotpSecret().isBlank()) {
            throw new BusinessException(400, "未绑定Google验证器，请先绑定");
        }
        if (!totpUtil.verify(admin.getTotpSecret(), totpCode.trim())) {
            throw new BusinessException(400, "Google验证码错误");
        }
    }

    @Override
    public void changePassword(Long adminId, AdminPasswordChangeDTO dto) {
        SysAdmin admin = sysAdminMapper.selectById(adminId);
        if (admin == null) {
            throw new BusinessException(404, "管理员不存在");
        }
        if (!passwordEncoder.matches(dto.getOldPassword(), admin.getPassword())) {
            throw new BusinessException(400, "原密码不正确");
        }
        if (dto.getOldPassword().equals(dto.getNewPassword())) {
            throw new BusinessException(400, "新密码不能与原密码相同");
        }
        SysAdmin update = new SysAdmin();
        update.setId(adminId);
        update.setPassword(passwordEncoder.encode(dto.getNewPassword()));
        sysAdminMapper.updateById(update);
        // 改密后让已签发的旧令牌失效
        revokeAdminTokens(adminId);
    }

    @Override
    public void unbindTotp(Long adminId, AdminTotpUnbindDTO dto) {
        SysAdmin admin = sysAdminMapper.selectById(adminId);
        if (admin == null) {
            throw new BusinessException(404, "管理员不存在");
        }
        if (!passwordEncoder.matches(dto.getPassword(), admin.getPassword())) {
            throw new BusinessException(400, "登录密码不正确");
        }
        if (admin.getTotpSecret() == null || admin.getTotpSecret().isBlank()) {
            throw new BusinessException(400, "当前未绑定Google验证器");
        }
        if (dto.getTotpCode() == null || dto.getTotpCode().isBlank()
                || !totpUtil.verify(admin.getTotpSecret(), dto.getTotpCode().trim())) {
            throw new BusinessException(400, "Google验证码错误");
        }
        SysAdmin update = new SysAdmin();
        update.setId(adminId);
        update.setTotpSecret("");
        sysAdminMapper.updateById(update);
        revokeAdminTokens(adminId);
    }

    @Override
    public void verifySensitiveActionIfBound(Long adminId, String totpCode) {
        if (adminId == null || !isTotpBound(adminId)) {
            return;
        }
        verifyTotpForSensitiveAction(adminId, totpCode);
    }

    /** 写入管理员令牌失效时间点，旧 JWT 在过滤器中被拒绝 */
    private void revokeAdminTokens(Long adminId) {
        try {
            long revokedBefore = System.currentTimeMillis() / 1000 * 1000;
            stringRedisTemplate.opsForValue().set(
                    TOKEN_REVOKED_KEY + adminId,
                    String.valueOf(revokedBefore),
                    TOKEN_REVOKED_TTL);
        } catch (Exception e) {
            // Redis 不可用时不影响主流程
        }
    }

    private LoginResult issueLoginResult(SysAdmin admin) {
        List<String> permissions = loadAdminPermissions(admin.getId());
        String token = jwtUtil.generate(admin.getId(), "ADMIN", permissions);
        LoginResult result = LoginResult.from(token, admin.getId(), admin.getUsername(), admin.getNickname(), "ADMIN");
        result.setPermissions(permissions);
        return result;
    }

    private List<String> loadAdminPermissions(Long adminId) {
        List<SysAdminRole> adminRoles = sysAdminRoleMapper.selectList(
                new LambdaQueryWrapper<SysAdminRole>().eq(SysAdminRole::getAdminId, adminId));
        if (adminRoles.isEmpty()) {
            return Collections.emptyList();
        }
        List<Long> roleIds = adminRoles.stream().map(SysAdminRole::getRoleId).collect(Collectors.toList());
        List<SysRolePermission> rps = sysRolePermissionMapper.selectList(
                new LambdaQueryWrapper<SysRolePermission>().in(SysRolePermission::getRoleId, roleIds));
        if (rps.isEmpty()) {
            return Collections.emptyList();
        }
        List<Long> permIds = rps.stream().map(SysRolePermission::getPermissionId).distinct().collect(Collectors.toList());
        List<SysPermission> perms = sysPermissionMapper.selectBatchIds(permIds);
        return perms.stream()
                .filter(p -> "管理后台".equals(p.getPlatform()))
                .map(SysPermission::getCode)
                .collect(Collectors.toList());
    }
}
