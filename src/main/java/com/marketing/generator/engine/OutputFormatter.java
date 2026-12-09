package com.marketing.generator.engine;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class OutputFormatter {

    private OutputFormatter() {
    }

    private static final DateTimeFormatter TIME_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");

    private static final Pattern MARKDOWN_PATTERN = Pattern.compile("[#*_>`~\\[\\]()!|\\-]");
    private static final Pattern EMOJI_PATTERN = Pattern.compile(
            "[\\x{1F300}-\\x{1FAFF}\\x{2600}-\\x{27BF}\\x{FE00}-\\x{FE0F}\\x{2190}-\\x{21FF}\\x{2B00}-\\x{2BFF}]");
    private static final Pattern TITLE_PATTERN = Pattern.compile("(?m)^\\s*#{1,6}\\s*(.+?)\\s*$");
    private static final Pattern HASHTAG_PATTERN = Pattern.compile("#[^#\\n]*?#");
    private static final Pattern WEIBO_MARKER_PATTERN = Pattern.compile("微博[0-9一二三四五六七八九十]");
    private static final Pattern SEPARATOR_PATTERN = Pattern.compile("-{3,}");

    public static String format(String platform, String rawContent, String brand) {
        String content = rawContent == null ? "" : rawContent;
        int count = countChars(content);
        String time = LocalDateTime.now().format(TIME_FMT);
        String safeBrand = brand == null ? "" : brand;

        StringBuilder sb = new StringBuilder();
        sb.append("# ").append(platform).append("营销内容报告\n");
        sb.append("品牌：").append(safeBrand).append("\n");
        sb.append("生成时间：").append(time).append("\n");
        sb.append("---\n");
        sb.append(content);
        if (!content.isEmpty() && !content.endsWith("\n")) {
            sb.append("\n");
        }
        sb.append("---\n");
        sb.append("字数统计：").append(count).append("字\n");

        int threshold = threshold(platform);
        if (threshold > 0) {
            if (count > threshold) {
                sb.append("🚫 字数").append(count).append("已超过").append(threshold).append("字上限\n");
            } else if (count * 5 >= threshold * 4) {
                sb.append("⚠️ 字数已达").append(threshold).append("字阈值的80%\n");
            }
        }

        if (isWeibo(platform)) {
            int posts = countWeiboPosts(content);
            int tags = countHashtags(content);
            sb.append("微博条数：").append(posts).append(" 条，话题标签：").append(tags).append(" 个\n");
        }

        return sb.toString();
    }

    public static int countChars(String text) {
        if (text == null || text.isEmpty()) {
            return 0;
        }
        String stripped = MARKDOWN_PATTERN.matcher(text).replaceAll("");
        stripped = EMOJI_PATTERN.matcher(stripped).replaceAll("");
        int n = 0;
        for (int i = 0; i < stripped.length(); i++) {
            if (!Character.isWhitespace(stripped.charAt(i))) {
                n++;
            }
        }
        return n;
    }

    public static String extractTitle(String content) {
        if (content == null || content.isEmpty()) {
            return "";
        }
        Matcher m = TITLE_PATTERN.matcher(content);
        if (m.find()) {
            return m.group(1).trim();
        }
        for (String line : content.split("\n")) {
            String t = line.trim();
            if (!t.isEmpty()) {
                return t;
            }
        }
        return "";
    }

    public static int countWeiboPosts(String content) {
        if (content == null || content.isBlank()) {
            return 0;
        }
        Matcher markers = WEIBO_MARKER_PATTERN.matcher(content);
        int count = 0;
        while (markers.find()) {
            count++;
        }
        if (count > 0) {
            return count;
        }
        String[] parts = SEPARATOR_PATTERN.split(content);
        int segs = 0;
        for (String p : parts) {
            if (!p.isBlank()) {
                segs++;
            }
        }
        return segs;
    }

    public static int countHashtags(String content) {
        if (content == null || content.isEmpty()) {
            return 0;
        }
        Matcher m = HASHTAG_PATTERN.matcher(content);
        int count = 0;
        while (m.find()) {
            count++;
        }
        return count;
    }

    private static int threshold(String platform) {
        if (platform == null) {
            return 0;
        }
        if (platform.contains("小红书")) {
            return 1000;
        }
        if (platform.contains("抖音")) {
            return 500;
        }
        if (platform.contains("B站")) {
            return 2000;
        }
        if (platform.contains("数字人")) {
            return 250;
        }
        if (platform.contains("公众号")) {
            return 1500;
        }
        if (platform.contains("微博")) {
            return 140;
        }
        return 0;
    }

    private static boolean isWeibo(String platform) {
        return platform != null && platform.contains("微博");
    }
}
