package com.marketing.generator.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

@Data
@Schema(description = "登录返回结果")
public class LoginResult {

    @Schema(description = "JWT 令牌", example = "eyJhbGciOiJIUzI1NiJ9.xxx.xxx")
    private String token;

    @Schema(description = "用户ID", example = "1")
    private Long userId;

    @Schema(description = "用户名", example = "admin")
    private String username;

    @Schema(description = "昵称", example = "管理员")
    private String nickname;

    @Schema(description = "角色", example = "ADMIN")
    private String role;

    @Schema(description = "权限编码列表")
    private java.util.List<String> permissions;

    @Schema(description = "是否需要MFA验证(已绑定TOTP但未传验证码时为true)")
    private Boolean mfaRequired;

    @Schema(description = "是否需要绑定TOTP(未绑定TOTP时为true，需跳转绑定页)")
    private Boolean totpBindRequired;

    @Schema(description = "MFA临时令牌(用于绑定/验证流程，有效期5分钟)")
    private String mfaToken;

    @Schema(description = "刷新令牌(用于 access token 过期后换取新令牌，一次性)")
    private String refreshToken;

    public static LoginResult from(String token, Long userId, String username, String nickname, String role) {
        LoginResult result = new LoginResult();
        result.token = token;
        result.userId = userId;
        result.username = username;
        result.nickname = nickname;
        result.role = role;
        return result;
    }
}
