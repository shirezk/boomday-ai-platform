package com.marketing.generator.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@Schema(description = "B5 工作空间成员视图")
public class WorkspaceMemberVO {

    private Long id;

    private Long workspaceId;

    private Long userId;

    private String username;

    private String nickname;

    private String role;

    private Integer status;

    private LocalDateTime createdAt;
}
