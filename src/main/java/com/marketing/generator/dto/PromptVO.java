package com.marketing.generator.dto;

import com.marketing.generator.entity.SysPrompt;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@Schema(description = "提示词视图")
public class PromptVO {

    @Schema(description = "主键ID", example = "1")
    private Long id;

    @Schema(description = "提示词编码(唯一)", example = "xhs_system")
    private String code;

    @Schema(description = "提示词名称", example = "小红书系统提示词")
    private String name;

    @Schema(description = "平台/用途", example = "xhs")
    private String platform;

    @Schema(description = "所属频道(可选)", example = "xiaohongshu")
    private String channel;

    @Schema(description = "所属模块/场景", example = "marketing")
    private String module;

    @Schema(description = "发布状态: draft/published/offline", example = "published")
    private String promptStatus;

    @Schema(description = "是否A/B实验: 0否 1是", example = "0")
    private Integer isAbTest;

    @Schema(description = "类型: system/user/default", example = "system")
    private String promptType;

    @Schema(description = "关联模型", example = "deepseek-chat")
    private String model;

    @Schema(description = "提示词内容", example = "你是一个小红书文案写作助手...")
    private String content;

    @Schema(description = "是否启用: 1启用 0禁用", example = "1")
    private Integer enabled;

    @Schema(description = "备注", example = "默认系统提示词")
    private String remark;

    @Schema(description = "创建时间", example = "2025-06-23T10:00:00")
    private LocalDateTime createTime;

    @Schema(description = "更新时间", example = "2025-06-23T10:00:00")
    private LocalDateTime updateTime;

    public static PromptVO from(SysPrompt entity) {
        PromptVO vo = new PromptVO();
        vo.setId(entity.getId());
        vo.setCode(entity.getCode());
        vo.setName(entity.getName());
        vo.setPlatform(entity.getPlatform());
        vo.setChannel(entity.getChannel());
        vo.setModule(entity.getModule());
        vo.setPromptStatus(entity.getPromptStatus());
        vo.setIsAbTest(entity.getIsAbTest());
        vo.setPromptType(entity.getPromptType());
        vo.setModel(entity.getModel());
        vo.setContent(entity.getContent());
        vo.setEnabled(entity.getEnabled());
        vo.setRemark(entity.getRemark());
        vo.setCreateTime(entity.getCreateTime());
        vo.setUpdateTime(entity.getUpdateTime());
        return vo;
    }
}
