package com.marketing.generator.dto;

import com.marketing.generator.entity.Workspace;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

@Data
@Schema(description = "工作空间")
public class WorkspaceVO {

    private Long id;
    private String name;
    private Long ownerUserId;
    private String plan;
    private Integer seatLimit;
    private Integer status;

    public static WorkspaceVO from(Workspace workspace) {
        if (workspace == null) {
            return null;
        }
        WorkspaceVO vo = new WorkspaceVO();
        vo.setId(workspace.getId());
        vo.setName(workspace.getName());
        vo.setOwnerUserId(workspace.getOwnerUserId());
        vo.setPlan(workspace.getPlan());
        vo.setSeatLimit(workspace.getSeatLimit());
        vo.setStatus(workspace.getStatus());
        return vo;
    }
}
