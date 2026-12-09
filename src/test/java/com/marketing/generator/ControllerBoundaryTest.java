package com.marketing.generator;

import com.marketing.generator.common.BusinessException;
import com.marketing.generator.common.GlobalExceptionHandler;
import com.marketing.generator.controller.user.AuditAppealController;
import com.marketing.generator.controller.user.UserAuthController;
import com.marketing.generator.entity.AuditAppeal;
import com.marketing.generator.service.AuditAppealService;
import com.marketing.generator.service.StorageService;
import com.marketing.generator.service.UserLoginLogService;
import com.marketing.generator.service.UserService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * B9 接口级测试：覆盖 HTTP 边界的参数校验、统一异常返回与状态码映射。
 * 使用 standalone MockMvc，不加载数据库与完整安全链，聚焦控制器契约。
 */
class ControllerBoundaryTest {

    @BeforeEach
    void setUpSecurityContext() {
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(10L, null, List.of()));
    }

    @AfterEach
    void clearSecurityContext() {
        SecurityContextHolder.clearContext();
    }

    private MockMvc authMvc(UserService userService) {
        return MockMvcBuilders.standaloneSetup(
                        new UserAuthController(userService, mock(StorageService.class),
                                mock(UserLoginLogService.class)))
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
    }

    private MockMvc appealMvc(AuditAppealService appealService) {
        return MockMvcBuilders.standaloneSetup(new AuditAppealController(appealService))
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
    }

    @Test
    void login_blankCredentials_returns400WithValidationMessage() throws Exception {
        MockMvc mvc = authMvc(mock(UserService.class));

        mvc.perform(post("/api/user/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"\",\"password\":\"\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(400))
                .andExpect(jsonPath("$.message").value(
                        org.hamcrest.Matchers.containsString("用户名或邮箱不能为空")));
    }

    @Test
    void forgotPassword_invalidEmail_returns400() throws Exception {
        MockMvc mvc = authMvc(mock(UserService.class));

        mvc.perform(post("/api/user/forgot-password")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"not-an-email\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(400))
                .andExpect(jsonPath("$.message").value(
                        org.hamcrest.Matchers.containsString("邮箱格式不正确")));
    }

    @Test
    void resetPassword_shortPassword_returns400() throws Exception {
        MockMvc mvc = authMvc(mock(UserService.class));

        mvc.perform(post("/api/user/reset-password")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"a@b.com\",\"code\":\"123456\",\"newPassword\":\"123\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(400))
                .andExpect(jsonPath("$.message").value(
                        org.hamcrest.Matchers.containsString("密码长度需在8-64位之间")));
    }

    @Test
    void forgotPassword_validEmail_returns200() throws Exception {
        UserService userService = mock(UserService.class);
        MockMvc mvc = authMvc(userService);

        mvc.perform(post("/api/user/forgot-password")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"a@b.com\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200));

        verify(userService).requestPasswordReset("a@b.com");
    }

    @Test
    void mfaVerify_blankToken_returns400() throws Exception {
        MockMvc mvc = authMvc(mock(UserService.class));

        mvc.perform(post("/api/user/mfa/verify")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"mfaToken\":\"\",\"code\":\"\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(400));
    }

    @Test
    void submitAppeal_blankReason_returns400() throws Exception {
        MockMvc mvc = appealMvc(mock(AuditAppealService.class));

        mvc.perform(post("/api/audit/appeals")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"auditRecordId\":1,\"reason\":\"\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(400))
                .andExpect(jsonPath("$.message").value(
                        org.hamcrest.Matchers.containsString("申诉理由不能为空")));
    }

    @Test
    void submitAppeal_forbidden_returns403FromBusinessException() throws Exception {
        AuditAppealService appealService = mock(AuditAppealService.class);
        when(appealService.submit(anyLong(), any()))
                .thenThrow(new BusinessException(403, "无权申诉他人的审核记录"));
        MockMvc mvc = appealMvc(appealService);

        mvc.perform(post("/api/audit/appeals")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"auditRecordId\":1,\"reason\":\"误杀\"}"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value(403))
                .andExpect(jsonPath("$.message").value("无权申诉他人的审核记录"));
    }

    @Test
    void submitAppeal_success_returns200() throws Exception {
        AuditAppealService appealService = mock(AuditAppealService.class);
        AuditAppeal appeal = new AuditAppeal();
        appeal.setId(5L);
        appeal.setUserId(10L);
        appeal.setStatus("pending");
        when(appealService.submit(eq(10L), any())).thenReturn(appeal);
        MockMvc mvc = appealMvc(appealService);

        mvc.perform(post("/api/audit/appeals")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"auditRecordId\":1,\"reason\":\"误杀\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data.id").value(5))
                .andExpect(jsonPath("$.data.status").value("pending"));
    }
}
