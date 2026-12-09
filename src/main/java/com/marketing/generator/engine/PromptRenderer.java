package com.marketing.generator.engine;

import java.util.Map;

public final class PromptRenderer {

    private PromptRenderer() {
    }

    public static String render(String template, Map<String, String> vars) {
        if (template == null) {
            return "";
        }
        String result = template;
        if (vars != null) {
            for (Map.Entry<String, String> entry : vars.entrySet()) {
                String key = "{" + entry.getKey() + "}";
                String value = entry.getValue() == null ? "" : entry.getValue();
                result = result.replace(key, value);
            }
        }
        return result;
    }
}
