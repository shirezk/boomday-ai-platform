package com.marketing.generator.dto.aitoearn;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

@Data
@Schema(description = "授权URL响应")
public class AuthorizeUrlVO {
    @Schema(description = "授权URL")
    private String url;

    @Schema(description = "授权会话ID")
    private String sessionId;

    @Schema(description = "会话过期时间")
    private String expiresAt;
}
