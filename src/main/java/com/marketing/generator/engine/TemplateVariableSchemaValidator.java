package com.marketing.generator.engine;

import cn.hutool.json.JSONArray;
import cn.hutool.json.JSONObject;
import cn.hutool.json.JSONUtil;
import com.marketing.generator.common.BusinessException;
import org.springframework.util.StringUtils;

import java.util.HashSet;
import java.util.Set;

/**
 * A6: 校验模板预填参数(templateConfig)是否满足变量 schema 声明的必填项。
 * <p>
 * variableSchema 格式: {"variables":[{"name":"topic","required":true,"type":"string"}, ...]}<br>
 * templateConfig 可为 {"module":"...","params":{...}} 或顶层平铺键值。
 * 任一 schema 缺失/解析异常均跳过校验（向后兼容），仅当声明的必填变量在 config 中缺失时抛错。
 */
public final class TemplateVariableSchemaValidator {

    private TemplateVariableSchemaValidator() {
    }

    public static void validate(String templateConfig, String variableSchema) {
        if (!StringUtils.hasText(variableSchema)) {
            return;
        }
        JSONObject schema;
        try {
            schema = JSONUtil.parseObj(variableSchema);
        } catch (Exception e) {
            return;
        }
        JSONArray variables = schema.getJSONArray("variables");
        if (variables == null || variables.isEmpty()) {
            return;
        }
        Set<String> present = collectKeys(templateConfig);
        for (int i = 0; i < variables.size(); i++) {
            JSONObject v = variables.getJSONObject(i);
            if (v == null) {
                continue;
            }
            Boolean required = v.getBool("required", Boolean.FALSE);
            if (!Boolean.TRUE.equals(required)) {
                continue;
            }
            String name = v.getStr("name");
            if (!StringUtils.hasText(name)) {
                continue;
            }
            if (!present.contains(name)) {
                throw new BusinessException(400, "模板缺少必填变量: " + name);
            }
        }
    }

    private static Set<String> collectKeys(String templateConfig) {
        Set<String> keys = new HashSet<>();
        if (!StringUtils.hasText(templateConfig)) {
            return keys;
        }
        try {
            JSONObject obj = JSONUtil.parseObj(templateConfig);
            keys.addAll(obj.keySet());
            JSONObject params = obj.getJSONObject("params");
            if (params != null) {
                keys.addAll(params.keySet());
            }
        } catch (Exception ignored) {
            // config 非 JSON 时跳过
        }
        return keys;
    }
}
