package com.marketing.generator.dto.aitoearn;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.util.List;

@Data
@Schema(description = "授权状态响应")
public class AuthStatusVO {
    @Schema(description = "会话ID")
    private String sessionId;

    @Schema(description = "授权状态: pending/completed/failed")
    private String status;

    @Schema(description = "是否需要选择二级账号")
    private Boolean requiresSelection;

    @Schema(description = "首个账号ID")
    private String accountId;

    @Schema(description = "账号ID列表")
    private List<String> accountIds;

    @Schema(description = "错误码")
    private Integer errorCode;
}
