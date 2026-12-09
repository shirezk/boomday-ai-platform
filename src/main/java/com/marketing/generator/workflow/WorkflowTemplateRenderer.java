package com.marketing.generator.workflow;

import cn.hutool.json.JSONUtil;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 工作流变量渲染：支持 ${input.x}、${steps.key.field}、${index}。
 * 只做白名单变量替换，不做表达式求值。
 */
public final class WorkflowTemplateRenderer {

    private static final Pattern PLACEHOLDER = Pattern.compile("\\$\\{([^}]+)}");

    private WorkflowTemplateRenderer() {
    }

    public static String render(String template, Map<String, Object> input,
                                Map<String, Map<String, Object>> stepOutputs, int index) {
        if (template == null || template.isEmpty()) {
            return template;
        }
        Object value = renderValue(template, input, stepOutputs, index);
        return value == null ? "" : stringify(value);
    }

    public static Object renderValue(String template, Map<String, Object> input,
                                     Map<String, Map<String, Object>> stepOutputs, int index) {
        if (template == null) {
            return null;
        }
        Matcher matcher = PLACEHOLDER.matcher(template.trim());
        if (matcher.matches()) {
            return resolve(matcher.group(1), input, stepOutputs, index);
        }
        StringBuffer sb = new StringBuffer();
        matcher.reset();
        while (matcher.find()) {
            Object value = resolve(matcher.group(1), input, stepOutputs, index);
            matcher.appendReplacement(sb, Matcher.quoteReplacement(stringify(value)));
        }
        matcher.appendTail(sb);
        return sb.toString();
    }

    public static Map<String, Object> renderParams(Map<String, Object> params, Map<String, Object> input,
                                                   Map<String, Map<String, Object>> stepOutputs, int index) {
        Map<String, Object> result = new LinkedHashMap<>();
        if (params == null) {
            return result;
        }
        for (Map.Entry<String, Object> entry : params.entrySet()) {
            Object value = entry.getValue();
            if (value instanceof String text) {
                result.put(entry.getKey(), renderValue(text, input, stepOutputs, index));
            } else {
                result.put(entry.getKey(), value);
            }
        }
        return result;
    }

    private static Object resolve(String expression, Map<String, Object> input,
                                  Map<String, Map<String, Object>> stepOutputs, int index) {
        if (expression == null) {
            return "";
        }
        String expr = expression.trim();
        if ("index".equals(expr)) {
            return index;
        }
        if (expr.startsWith("input.")) {
            return input == null ? "" : input.get(expr.substring("input.".length()));
        }
        if (expr.startsWith("steps.")) {
            String rest = expr.substring("steps.".length());
            int dot = rest.indexOf('.');
            if (dot <= 0) {
                return "";
            }
            String stepKey = rest.substring(0, dot);
            String field = rest.substring(dot + 1);
            Map<String, Object> outputs = stepOutputs == null ? null : stepOutputs.get(stepKey);
            return outputs == null ? "" : outputs.get(field);
        }
        return "";
    }

    public static String stringify(Object value) {
        if (value == null) {
            return "";
        }
        if (value instanceof String text) {
            return text;
        }
        if (value instanceof List<?> list) {
            StringBuilder sb = new StringBuilder();
            for (Object item : list) {
                if (sb.length() > 0) {
                    sb.append("、");
                }
                sb.append(stringify(item));
            }
            return sb.toString();
        }
        if (value instanceof Map<?, ?> || value instanceof Iterable<?>) {
            return JSONUtil.toJsonStr(value);
        }
        return String.valueOf(value);
    }

    public static int intValue(Object value, int fallback) {
        if (value == null) {
            return fallback;
        }
        if (value instanceof Number number) {
            return number.intValue();
        }
        try {
            return Integer.parseInt(String.valueOf(value).trim());
        } catch (Exception e) {
            return fallback;
        }
    }

    public static boolean boolValue(Object value, boolean fallback) {
        if (value == null) {
            return fallback;
        }
        if (value instanceof Boolean bool) {
            return bool;
        }
        return Boolean.parseBoolean(String.valueOf(value));
    }
}
