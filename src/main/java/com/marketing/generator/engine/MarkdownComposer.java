package com.marketing.generator.engine;

import java.util.List;
import java.util.regex.Pattern;

public final class MarkdownComposer {

    private static final Pattern THINK_PATTERN = Pattern.compile("(?s)<think>.*?</think>");
    private static final Pattern THINK_OPEN_PATTERN = Pattern.compile("(?s)<think>.*");
    private static final Pattern THINK_CLOSE_PATTERN = Pattern.compile("(?s).*</think>");
    private static final Pattern BARE_IMAGE_PATTERN = Pattern.compile("!\\s*(https?://\\S+)");

    private MarkdownComposer() {
    }

    public static String compose(String content, List<String> imageUrls) {
        String body = cleanContent(content);

        StringBuilder sb = new StringBuilder();
        if (imageUrls != null && !imageUrls.isEmpty()) {
            for (String url : imageUrls) {
                if (url == null || url.isBlank()) {
                    continue;
                }
                sb.append("![](").append(url).append(")\n");
            }
        }

        if (sb.length() > 0) {
            sb.append("\n");
            sb.append(body);
            return sb.toString();
        }
        return body;
    }

    private static String cleanContent(String content) {
        if (content == null || content.isEmpty()) {
            return "";
        }
        String s = content;
        s = THINK_PATTERN.matcher(s).replaceAll("");
        s = THINK_OPEN_PATTERN.matcher(s).replaceAll("");
        s = THINK_CLOSE_PATTERN.matcher(s).replaceAll("");
        s = BARE_IMAGE_PATTERN.matcher(s).replaceAll("![]($1)");
        s = collapseBlankLines(s);
        return s.trim();
    }

    private static String collapseBlankLines(String s) {
        String[] lines = s.split("\\R", -1);
        StringBuilder sb = new StringBuilder();
        int blank = 0;
        for (String line : lines) {
            if (line.trim().isEmpty()) {
                blank++;
                if (blank > 1) {
                    continue;
                }
            } else {
                blank = 0;
            }
            if (sb.length() > 0) {
                sb.append("\n");
            }
            sb.append(line);
        }
        return sb.toString();
    }
}
