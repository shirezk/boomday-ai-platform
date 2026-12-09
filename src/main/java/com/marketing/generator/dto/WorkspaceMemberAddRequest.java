package com.marketing.generator.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Data
@Schema(description = "B5 添加工作空间成员")
public class WorkspaceMemberAddRequest {

    @NotNull(message = "用户ID不能为空")
    @Schema(description = "成员用户ID")
    private Long userId;

    @Schema(description = "角色: admin/member，默认 member", example = "member")
    private String role;
}
