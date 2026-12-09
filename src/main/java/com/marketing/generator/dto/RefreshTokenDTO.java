package com.marketing.generator.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import lombok.Data;

@Data
@Schema(description = "刷新登录令牌请求")
public class RefreshTokenDTO {

    @NotBlank(message = "refreshToken 不能为空")
    @Schema(description = "登录时下发的刷新令牌")
    private String refreshToken;
}
