package com.marketing.generator.dto;

import com.marketing.generator.entity.SysPrompt;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * C 端提示词模板库视图
 */
@Data
@Schema(description = "提示词模板库视图")
public class PromptGalleryVO {

    @Schema(description = "主键ID", example = "1")
    private Long id;

    @Schema(description = "提示词名称", example = "小红书爆款种草笔记")
    private String name;

    @Schema(description = "描述/备注", example = "用于生成 3 篇不同风格的小红书种草笔记")
    private String description;

    @Schema(description = "分类", example = "文案")
    private String category;

    @Schema(description = "标签列表", example = "[\"小红书\",\"种草\"]")
    private List<String> tags;

    @Schema(description = "变量名列表", example = "[\"brand\",\"hot_topic\"]")
    private List<String> variables;

    @Schema(description = "使用次数", example = "12")
    private Integer usageCount;

    @Schema(description = "提示词内容", example = "你是小红书爆款文案专家...")
    private String content;

    @Schema(description = "所属模块", example = "marketing")
    private String module;

    @Schema(description = "适用页面路径", example = "/generate")
    private String targetPath;

    @Schema(description = "预填参数(JSON字符串)", example = "{\"platform\":\"小红书\"}")
    private String targetParams;

    @Schema(description = "模板类型：parameter=参数模板，system=系统指令模板")
    private String templateKind;

    @Schema(description = "模板使用说明")
    private String templateHint;

    public static PromptGalleryVO from(SysPrompt entity) {
        PromptGalleryVO vo = new PromptGalleryVO();
        vo.setId(entity.getId());
        vo.setName(entity.getName());
        vo.setDescription(entity.getRemark());
        vo.setCategory(entity.getCategory());
        vo.setTags(parseCsv(entity.getTags()));
        vo.setVariables(parseVariableNames(entity.getVariables()));
        vo.setUsageCount(entity.getUsageCount() != null ? entity.getUsageCount() : 0);
        vo.setContent(entity.getContent());
        vo.setModule(entity.getModule());
        vo.setTargetPath(entity.getTargetPath());
        vo.setTargetParams(entity.getTargetParams());
        boolean parameterTemplate = entity.getTargetPath() != null && !entity.getTargetPath().isBlank();
        vo.setTemplateKind(parameterTemplate ? "parameter" : "system");
        vo.setTemplateHint(parameterTemplate
                ? "参数模板：使用后只预填目标页面字段，正文不会进入系统提示词"
                : "系统指令模板：使用后作为提示词内容，不会自动注入生成系统提示词");
        return vo;
    }

    private static List<String> parseCsv(String raw) {
        if (raw == null || raw.isBlank()) {
            return Collections.emptyList();
        }
        String[] parts = raw.split("[,，]");
        List<String> result = new ArrayList<>(parts.length);
        for (String p : parts) {
            String s = p.trim();
            if (!s.isEmpty()) {
                result.add(s);
            }
        }
        return result;
    }

    /**
     * 解析 variables JSON 字符串为变量名列表
     * 兼容两种格式:
     *  - JSON 数组对象: [{"name":"brand","type":"string",...}]
     *  - JSON 字符串数组: ["brand","hot_topic"]
     */
    private static List<String> parseVariableNames(String variablesJson) {
        if (variablesJson == null || variablesJson.isBlank()) {
            return Collections.emptyList();
        }
        String trimmed = variablesJson.trim();
        List<String> result = new ArrayList<>();
        try {
            if (trimmed.startsWith("[")) {
                if (trimmed.contains("\"name\"")) {
                    // 对象数组形式, 提取 name 字段
                    java.util.regex.Matcher m = java.util.regex.Pattern
                            .compile("\"name\"\\s*:\\s*\"([^\"]+)\"")
                            .matcher(trimmed);
                    while (m.find()) {
                        result.add(m.group(1));
                    }
                } else {
                    // 字符串数组形式
                    java.util.regex.Matcher m = java.util.regex.Pattern
                            .compile("\"([^\"]+)\"")
                            .matcher(trimmed);
                    while (m.find()) {
                        result.add(m.group(1));
                    }
                }
            }
        } catch (Exception ignored) {
            // 解析失败返回空列表,不抛出异常
        }
        return result;
    }
}
