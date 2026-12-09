package com.marketing.generator.service;

import org.springframework.stereotype.Component;

import java.util.HashMap;
import java.util.Map;

@Component
public class PermissionMapping {

    private static final Map<String, String> PERMISSION_LABELS = new HashMap<>();

    static {
        PERMISSION_LABELS.put("user:marketing", "文案生成");
        PERMISSION_LABELS.put("user:marketing:xiaohongshu", "AI营销-小红书");
        PERMISSION_LABELS.put("user:marketing:douyin", "AI营销-抖音");
        PERMISSION_LABELS.put("user:marketing:bilibili", "AI营销-B站");
        PERMISSION_LABELS.put("user:marketing:wechat", "AI营销-微信公众号");
        PERMISSION_LABELS.put("user:marketing:weibo", "AI营销-微博");
        PERMISSION_LABELS.put("user:marketing:zhihu", "AI营销-知乎");
        PERMISSION_LABELS.put("user:ai_image", "AI图片生成");
        PERMISSION_LABELS.put("user:ai_video", "AI视频生成");
    }

    public String resolvePermission(String platform, String videoModel, Boolean withImage) {
        if (platform == null) {
            return null;
        }
        switch (platform) {
            case "小红书":
                return "user:marketing:xiaohongshu";
            case "抖音":
                return "user:marketing:douyin";
            case "B站":
                return "user:marketing:bilibili";
            case "微信公众号":
                // 兼容历史数据/草稿中的“公众号”写法
            case "公众号":
                return "user:marketing:wechat";
            case "微博":
                return "user:marketing:weibo";
            case "知乎":
                return "user:marketing:zhihu";
            case "AI图片生成":
                return "user:ai_image";
            case "AI视频生成":
                return "user:ai_video";
            default:
                return null;
        }
    }

    public String resolvePermissionLabel(String code) {
        if (code == null) {
            return null;
        }
        return PERMISSION_LABELS.get(code);
    }
}
