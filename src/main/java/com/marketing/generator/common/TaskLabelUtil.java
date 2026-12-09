package com.marketing.generator.common;

import com.marketing.generator.entity.GenTask;
import org.springframework.util.StringUtils;

import java.util.Map;

/**
 * 任务通知文案工具：把模块与任务类型转换为用户可读的中文标题。
 */
public final class TaskLabelUtil {

    private static final Map<String, String> MODULE_LABELS = Map.ofEntries(
            Map.entry("marketing", "内容生成"),
            Map.entry("publish", "多平台发布"),
            Map.entry("audit", "内容审核"),
            Map.entry("office", "办公助手"),
            Map.entry("document", "文档生成"),
            Map.entry("code", "代码助手"),
            Map.entry("data", "数据分析"),
            Map.entry("translate", "翻译"),
            Map.entry("voice", "语音服务"),
            Map.entry("chatbot", "智能客服"),
            Map.entry("security", "安全审计"),
            Map.entry("canvas", "Canvas 动画"),
            Map.entry("prd", "PRD 生成"),
            Map.entry("db_design", "数据库设计"),
            Map.entry("ecommerce", "电商视觉"),
            Map.entry("image", "AI 配图"),
            Map.entry("video", "AI 视频"),
            Map.entry("agent", "AI Agent"),
            Map.entry("xhs", "小红书工作台"),
            Map.entry("wechat", "公众号工作台")
    );

    private TaskLabelUtil() {
    }

    public static String label(GenTask task) {
        if (task == null) {
            return "任务";
        }
        String prompt = task.getUserPrompt();
        if (StringUtils.hasText(prompt) && prompt.length() <= 20 && !prompt.contains("\n")) {
            return prompt.trim();
        }
        String module = task.getModule() == null ? "" : task.getModule();
        String label = MODULE_LABELS.get(module);
        if (StringUtils.hasText(label)) {
            return label;
        }
        return StringUtils.hasText(task.getTaskType()) ? task.getTaskType() : "任务";
    }

    public static String title(GenTask task, boolean success) {
        StringBuilder title = new StringBuilder(label(task));
        if (task != null && StringUtils.hasText(task.getPlatform())) {
            title.append(" · ").append(task.getPlatform());
        }
        if (task != null && StringUtils.hasText(task.getBrand())) {
            title.append(" · ").append(task.getBrand());
        }
        return title.append(success ? "已完成" : "失败").toString();
    }
}
