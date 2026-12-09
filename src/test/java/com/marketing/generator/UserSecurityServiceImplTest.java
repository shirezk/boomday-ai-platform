package com.marketing.generator;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import com.marketing.generator.common.BusinessException;
import com.marketing.generator.dto.LoginResult;
import com.marketing.generator.dto.UserLoginDTO;
import com.marketing.generator.entity.SysUser;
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
import com.marketing.generator.service.impl.UserServiceImpl;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * A9 找回密码与可选 MFA 单测。
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class UserSecurityServiceImplTest {

    @Mock
    private SysUserMapper sysUserMapper;
    @Mock
    private SysUserPermissionMapper sysUserPermissionMapper;
    @Mock
    private SysUserModelMapper sysUserModelMapper;
    @Mock
    private MembershipCreditGrantMapper membershipCreditGrantMapper;
    @Mock
    private PasswordEncoder passwordEncoder;
    @Mock
    private JwtUtil jwtUtil;
    @Mock
    private PointsService pointsService;
    @Mock
    private SysConfigService sysConfigService;
    @Mock
    private LoginAttemptService loginAttemptService;
    @Mock
    private RefreshTokenService refreshTokenService;
    @Mock
    private EmailVerificationService emailVerificationService;
    @Mock
    private NotificationService notificationService;
    @Mock
    private TotpUtil totpUtil;
    @Mock
    private MfaTokenService mfaTokenService;
    @Mock
    private org.springframework.data.redis.core.StringRedisTemplate stringRedisTemplate;

    private UserServiceImpl service;

    @BeforeAll
    static void initTableInfo() {
        MybatisConfiguration cfg = new MybatisConfiguration();
        MapperBuilderAssistant assistant = new MapperBuilderAssistant(cfg, "");
        assistant.setCurrentNamespace("test");
        TableInfoHelper.initTableInfo(assistant, SysUser.class);
    }

    @BeforeEach
    void setUp() {
        service = new UserServiceImpl(sysUserMapper, sysUserPermissionMapper, sysUserModelMapper,
                membershipCreditGrantMapper, passwordEncoder, jwtUtil,
                pointsService, sysConfigService, loginAttemptService, refreshTokenService,
                emailVerificationService, notificationService, totpUtil, mfaTokenService,
                stringRedisTemplate);
    }

    private SysUser user(Long id, Integer mfaEnabled, String secret) {
        SysUser u = new SysUser();
        u.setId(id);
        u.setUsername("alice");
        u.setPassword("hashed");
        u.setEmail("alice@example.com");
        u.setStatus(1);
        u.setMfaEnabled(mfaEnabled);
        u.setMfaSecret(secret);
        return u;
    }

    private void stubLoginIssuing() {
        when(sysUserPermissionMapper.selectPermissionCodesByUserId(anyLong())).thenReturn(List.of("gen:text"));
        when(jwtUtil.generate(anyLong(), anyString(), any())).thenReturn("jwt-token");
        when(refreshTokenService.issue(anyLong())).thenReturn("refresh-token");
    }

    @Test
    void requestPasswordReset_emailNotExists_isSilent() {
        when(sysUserMapper.selectOne(any())).thenReturn(null);

        service.requestPasswordReset("nobody@example.com");

        verify(emailVerificationService, never()).generateAndSend(anyString(), anyString());
    }

    @Test
    void requestPasswordReset_existing_sendsResetCode() {
        when(sysUserMapper.selectOne(any())).thenReturn(user(1L, 0, null));

        service.requestPasswordReset("alice@example.com");

        verify(emailVerificationService).generateAndSend("alice@example.com", "reset_password");
    }

    @Test
    void resetPassword_invalidCode_throws400() {
        when(emailVerificationService.verify(anyString(), anyString(), anyString())).thenReturn(false);

        BusinessException ex = assertThrows(BusinessException.class,
                () -> service.resetPassword("alice@example.com", "000000", "newpass123"));
        assertEquals(400, ex.getCode());
        verify(sysUserMapper, never()).updateById(any());
    }

    @Test
    void resetPassword_success_updatesPasswordAndNotifies() {
        when(emailVerificationService.verify("alice@example.com", "123456", "reset_password")).thenReturn(true);
        when(sysUserMapper.selectOne(any())).thenReturn(user(1L, 0, null));
        when(passwordEncoder.encode("newpass123")).thenReturn("new-hash");

        service.resetPassword("alice@example.com", "123456", "newpass123");

        ArgumentCaptor<SysUser> captor = ArgumentCaptor.forClass(SysUser.class);
        verify(sysUserMapper).updateById(captor.capture());
        assertEquals("new-hash", captor.getValue().getPassword());
        verify(loginAttemptService).onSuccess("user", "alice");
        verify(notificationService).notify(eq(1L), eq("security"), anyString(), anyString(), eq(true));
    }

    @Test
    void login_mfaEnabledWithoutCode_returnsMfaRequired() {
        SysUser u = user(1L, 1, "SECRET");
        when(sysUserMapper.selectOne(any())).thenReturn(u);
        when(passwordEncoder.matches("pwd", "hashed")).thenReturn(true);
        when(mfaTokenService.issue(1L)).thenReturn("mfa-token");

        UserLoginDTO dto = new UserLoginDTO();
        dto.setUsername("alice");
        dto.setPassword("pwd");
        LoginResult result = service.login(dto);

        assertTrue(result.getMfaRequired());
        assertEquals("mfa-token", result.getMfaToken());
        assertEquals(null, result.getToken());
    }

    @Test
    void login_mfaEnabledWrongCode_throws400() {
        SysUser u = user(1L, 1, "SECRET");
        when(sysUserMapper.selectOne(any())).thenReturn(u);
        when(passwordEncoder.matches("pwd", "hashed")).thenReturn(true);
        when(totpUtil.verify("SECRET", "111111")).thenReturn(false);

        UserLoginDTO dto = new UserLoginDTO();
        dto.setUsername("alice");
        dto.setPassword("pwd");
        dto.setTotpCode("111111");

        BusinessException ex = assertThrows(BusinessException.class, () -> service.login(dto));
        assertEquals(400, ex.getCode());
    }

    @Test
    void login_mfaEnabledCorrectCode_issuesToken() {
        SysUser u = user(1L, 1, "SECRET");
        when(sysUserMapper.selectOne(any())).thenReturn(u);
        when(passwordEncoder.matches("pwd", "hashed")).thenReturn(true);
        when(totpUtil.verify("SECRET", "123456")).thenReturn(true);
        stubLoginIssuing();

        UserLoginDTO dto = new UserLoginDTO();
        dto.setUsername("alice");
        dto.setPassword("pwd");
        dto.setTotpCode("123456");
        LoginResult result = service.login(dto);

        assertEquals("jwt-token", result.getToken());
        assertEquals("refresh-token", result.getRefreshToken());
    }

    @Test
    void login_mfaNotEnabled_unchanged() {
        SysUser u = user(1L, 0, null);
        when(sysUserMapper.selectOne(any())).thenReturn(u);
        when(passwordEncoder.matches("pwd", "hashed")).thenReturn(true);
        stubLoginIssuing();

        UserLoginDTO dto = new UserLoginDTO();
        dto.setUsername("alice");
        dto.setPassword("pwd");
        LoginResult result = service.login(dto);

        assertEquals("jwt-token", result.getToken());
        verify(mfaTokenService, never()).issue(anyLong());
    }

    @Test
    void mfaStatus_pendingWhenSecretButNotEnabled() {
        when(sysUserMapper.selectById(1L)).thenReturn(user(1L, 0, "SECRET"));

        Map<String, Object> status = service.mfaStatus(1L);

        assertEquals(false, status.get("enabled"));
        assertEquals(true, status.get("pending"));
    }

    @Test
    void setupMfa_whenEnabled_throws400() {
        when(sysUserMapper.selectById(1L)).thenReturn(user(1L, 1, "SECRET"));

        BusinessException ex = assertThrows(BusinessException.class, () -> service.setupMfa(1L));
        assertEquals(400, ex.getCode());
    }

    @Test
    void setupMfa_storesSecretAndReturnsQr() {
        when(sysUserMapper.selectById(1L)).thenReturn(user(1L, 0, null));
        when(totpUtil.generateSecret()).thenReturn("NEWSECRET");
        when(totpUtil.getOtpAuthUrl("NEWSECRET", "MarketGen", "alice")).thenReturn("otpauth://x");
        when(totpUtil.generateQrCodeDataUrl("NEWSECRET", "MarketGen", "alice")).thenReturn("data:image/png;base64,xx");

        Map<String, Object> result = service.setupMfa(1L);

        assertEquals("NEWSECRET", result.get("secret"));
        assertEquals("otpauth://x", result.get("otpauthUrl"));
        assertNotNull(result.get("qrCodeDataUrl"));
        ArgumentCaptor<SysUser> captor = ArgumentCaptor.forClass(SysUser.class);
        verify(sysUserMapper).updateById(captor.capture());
        assertEquals("NEWSECRET", captor.getValue().getMfaSecret());
        assertEquals(0, captor.getValue().getMfaEnabled());
    }

    @Test
    void enableMfa_withoutSecret_throws400() {
        when(sysUserMapper.selectById(1L)).thenReturn(user(1L, 0, null));

        BusinessException ex = assertThrows(BusinessException.class, () -> service.enableMfa(1L, "123456"));
        assertEquals(400, ex.getCode());
    }

    @Test
    void enableMfa_wrongCode_throws400() {
        when(sysUserMapper.selectById(1L)).thenReturn(user(1L, 0, "SECRET"));
        when(totpUtil.verify("SECRET", "000000")).thenReturn(false);

        BusinessException ex = assertThrows(BusinessException.class, () -> service.enableMfa(1L, "000000"));
        assertEquals(400, ex.getCode());
    }

    @Test
    void enableMfa_success_setsEnabled() {
        when(sysUserMapper.selectById(1L)).thenReturn(user(1L, 0, "SECRET"));
        when(totpUtil.verify("SECRET", "123456")).thenReturn(true);

        service.enableMfa(1L, "123456");

        ArgumentCaptor<SysUser> captor = ArgumentCaptor.forClass(SysUser.class);
        verify(sysUserMapper).updateById(captor.capture());
        assertEquals(1, captor.getValue().getMfaEnabled());
    }

    @Test
    void disableMfa_whenNotEnabled_throws400() {
        when(sysUserMapper.selectById(1L)).thenReturn(user(1L, 0, null));

        BusinessException ex = assertThrows(BusinessException.class, () -> service.disableMfa(1L, "123456"));
        assertEquals(400, ex.getCode());
    }

    @Test
    void disableMfa_success_clearsSecret() {
        when(sysUserMapper.selectById(1L)).thenReturn(user(1L, 1, "SECRET"));
        when(totpUtil.verify("SECRET", "123456")).thenReturn(true);

        service.disableMfa(1L, "123456");

        ArgumentCaptor<SysUser> captor = ArgumentCaptor.forClass(SysUser.class);
        verify(sysUserMapper).updateById(captor.capture());
        assertEquals(0, captor.getValue().getMfaEnabled());
        assertEquals("", captor.getValue().getMfaSecret());
    }

    @Test
    void verifyMfaLogin_invalidToken_throws401() {
        when(mfaTokenService.validate("bad")).thenReturn(null);

        BusinessException ex = assertThrows(BusinessException.class,
                () -> service.verifyMfaLogin("bad", "123456"));
        assertEquals(401, ex.getCode());
    }

    @Test
    void verifyMfaLogin_success_issuesTokenAndRevokes() {
        when(mfaTokenService.validate("mfa-token")).thenReturn(1L);
        when(sysUserMapper.selectById(1L)).thenReturn(user(1L, 1, "SECRET"));
        when(totpUtil.verify("SECRET", "123456")).thenReturn(true);
        stubLoginIssuing();

        LoginResult result = service.verifyMfaLogin("mfa-token", "123456");

        assertEquals("jwt-token", result.getToken());
        verify(mfaTokenService).revoke("mfa-token");
    }

    @Test
    void verifyMfaLogin_wrongCode_throws400() {
        when(mfaTokenService.validate("mfa-token")).thenReturn(1L);
        when(sysUserMapper.selectById(1L)).thenReturn(user(1L, 1, "SECRET"));
        when(totpUtil.verify("SECRET", "000000")).thenReturn(false);

        BusinessException ex = assertThrows(BusinessException.class,
                () -> service.verifyMfaLogin("mfa-token", "000000"));
        assertEquals(400, ex.getCode());
        verify(mfaTokenService, never()).revoke(anyString());
    }

    @Test
    void mfaStatus_enabledUser() {
        when(sysUserMapper.selectById(1L)).thenReturn(user(1L, 1, "SECRET"));

        Map<String, Object> status = service.mfaStatus(1L);

        assertEquals(true, status.get("enabled"));
        assertFalse((Boolean) status.get("pending"));
    }
}
