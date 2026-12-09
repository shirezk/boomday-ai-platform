package com.marketing.generator.engine;

import cn.hutool.json.JSONArray;
import cn.hutool.json.JSONObject;
import cn.hutool.json.JSONUtil;

public final class HotFormatter {

    private static final int TOP_N = 10;
    private static final int MAX_FALLBACK_LEN = 500;

    private HotFormatter() {
    }

    public static String format(String rawHotJson, String platform) {
        if (rawHotJson == null || rawHotJson.isBlank()) {
            return "";
        }
        try {
            JSONObject root = JSONUtil.parseObj(rawHotJson);
            JSONArray data = root.getJSONArray("data");
            if (data == null || data.isEmpty()) {
                return truncate(rawHotJson);
            }
            String name = platform == null ? "" : platform;
            StringBuilder sb = new StringBuilder();
            sb.append("实时").append(name).append("热点 TOP 10\n");
            int limit = Math.min(TOP_N, data.size());
            int seq = 0;
            for (int i = 0; i < limit; i++) {
                JSONObject item = data.getJSONObject(i);
                if (item == null) {
                    continue;
                }
                String title = item.getStr("title");
                if (title == null || title.isEmpty()) {
                    title = item.getStr("name");
                }
                if (title == null || title.isEmpty()) {
                    continue;
                }
                seq++;
                sb.append(seq).append(". ").append(title);
                String hot = item.getStr("hot");
                if (hot == null || hot.isEmpty()) {
                    hot = item.getStr("hotValue");
                }
                if (hot == null || hot.isEmpty()) {
                    hot = item.getStr("hot_value");
                }
                if (hot != null && !hot.isEmpty()) {
                    sb.append(" (").append(hot).append(")");
                }
                sb.append("\n");
            }
            if (seq == 0) {
                return truncate(rawHotJson);
            }
            return sb.toString().trim();
        } catch (Exception e) {
            return truncate(rawHotJson);
        }
    }

    private static String truncate(String s) {
        if (s == null) {
            return "";
        }
        return s.length() > MAX_FALLBACK_LEN ? s.substring(0, MAX_FALLBACK_LEN) : s;
    }
}
