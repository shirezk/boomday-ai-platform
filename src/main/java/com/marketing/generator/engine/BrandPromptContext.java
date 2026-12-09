package com.marketing.generator.engine;

import cn.hutool.json.JSONArray;
import cn.hutool.json.JSONObject;
import cn.hutool.json.JSONUtil;
import org.springframework.util.StringUtils;

/**
 * 将品牌快照 JSON 转换为提示词中的品牌档案段落。
 */
public final class BrandPromptContext {

    private BrandPromptContext() {
    }

    public static String format(String snapshotJson) {
        if (!StringUtils.hasText(snapshotJson)) {
            return "";
        }
        try {
            JSONObject obj = JSONUtil.parseObj(snapshotJson);
            StringBuilder sb = new StringBuilder();
            append(sb, "品牌", obj.getStr("name"));
            append(sb, "行业", obj.getStr("industry"));
            append(sb, "目标受众", obj.getStr("audience"));
            append(sb, "语气风格", obj.getStr("tone"));
            appendArray(sb, "禁用词", obj.getJSONArray("bannedWords"));
            append(sb, "Logo", obj.getStr("logoUrl"));
            appendArray(sb, "色板", obj.getJSONArray("palette"));
            appendArray(sb, "字体", obj.getJSONArray("fonts"));
            append(sb, "优秀案例", obj.getStr("cases"));
            // A7: 品牌素材库进入提示词上下文
            appendAssets(sb, obj.getJSONArray("assets"));
            if (sb.length() == 0) {
                return "";
            }
            return "【品牌档案】\n" + sb;
        } catch (Exception e) {
            return "";
        }
    }

    /**
     * A7: 从快照 JSON 解析出素材引用列表，供生成结果关联展示使用。
     */
    public static java.util.List<java.util.Map<String, Object>> parseAssets(String snapshotJson) {
        java.util.List<java.util.Map<String, Object>> result = new java.util.ArrayList<>();
        if (!StringUtils.hasText(snapshotJson)) {
            return result;
        }
        try {
            JSONArray arr = JSONUtil.parseObj(snapshotJson).getJSONArray("assets");
            if (arr == null) {
                return result;
            }
            for (int i = 0; i < arr.size(); i++) {
                JSONObject a = arr.getJSONObject(i);
                if (a == null) {
                    continue;
                }
                java.util.Map<String, Object> ref = new java.util.LinkedHashMap<>();
                ref.put("id", a.get("id"));
                ref.put("assetType", a.getStr("assetType"));
                ref.put("name", a.getStr("name"));
                ref.put("url", a.getStr("url"));
                result.add(ref);
            }
        } catch (Exception ignored) {
            // 快照格式异常时返回空列表，不影响主流程
        }
        return result;
    }

    private static void appendAssets(StringBuilder sb, JSONArray assets) {
        if (assets == null || assets.isEmpty()) {
            return;
        }
        sb.append("品牌素材：\n");
        for (int i = 0; i < assets.size(); i++) {
            JSONObject a = assets.getJSONObject(i);
            if (a == null) {
                continue;
            }
            String type = a.getStr("assetType");
            String name = a.getStr("name");
            String url = a.getStr("url");
            sb.append("- ").append(type == null ? "素材" : type);
            if (StringUtils.hasText(name)) {
                sb.append("《").append(name).append("》");
            }
            if (StringUtils.hasText(url)) {
                sb.append(" ").append(url);
            }
            sb.append('\n');
        }
    }

    private static void append(StringBuilder sb, String label, String value) {
        if (StringUtils.hasText(value)) {
            sb.append(label).append("：").append(value.trim()).append('\n');
        }
    }

    private static void appendArray(StringBuilder sb, String label, JSONArray array) {
        if (array != null && !array.isEmpty()) {
            sb.append(label).append("：").append(array.join("、")).append('\n');
        }
    }
}
