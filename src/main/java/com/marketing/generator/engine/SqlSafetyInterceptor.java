package com.marketing.generator.engine;

import com.marketing.generator.common.BusinessException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * SQL 安全拦截器：
 * 1. 只允许 SELECT，禁止 INSERT/UPDATE/DELETE/DROP/ALTER/TRUNCATE/CREATE 等
 * 2. 检测多语句（分号分隔）并拒绝
 * 3. 强制限制结果行数（默认 1000）
 * 4. 敏感字段脱敏
 */
@Component
public class SqlSafetyInterceptor {

    private static final Pattern FORBIDDEN_PATTERN = Pattern.compile(
            "\\b(INSERT|UPDATE|DELETE|DROP|ALTER|TRUNCATE|CREATE|GRANT|REVOKE|RENAME|REPLACE|MERGE|CALL|EXEC|EXECUTE|HANDLER|LOAD|OUTFILE|DUMPFILE)\\b",
            Pattern.CASE_INSENSITIVE);

    private static final Pattern SELECT_PATTERN = Pattern.compile(
            "^\\s*SELECT\\b", Pattern.CASE_INSENSITIVE);

    private static final Pattern LIMIT_PATTERN = Pattern.compile(
            "\\bLIMIT\\s+\\d+", Pattern.CASE_INSENSITIVE);

    private static final Set<String> SENSITIVE_FIELDS = Set.of(
            "password", "passwd", "pwd", "phone", "mobile", "idcard", "id_card",
            "idcardno", "credential", "secret", "token", "apikey", "api_key");

    @Value("${app.data-analysis.max-rows:1000}")
    private int maxRows;

    /**
     * 校验 SQL 并返回处理后的安全 SQL。
     */
    public ValidationResult validate(String sql) {
        if (sql == null || sql.isBlank()) {
            return ValidationResult.fail("SQL 不能为空");
        }
        String trimmed = sql.trim();
        // 去掉末尾分号
        if (trimmed.endsWith(";")) {
            trimmed = trimmed.substring(0, trimmed.length() - 1).trim();
        }
        // 多语句检测：去除末尾分号后仍含分号则视为多语句
        if (trimmed.contains(";")) {
            return ValidationResult.fail("不允许执行多条 SQL 语句");
        }
        // 必须以 SELECT 开头
        if (!SELECT_PATTERN.matcher(trimmed).find()) {
            return ValidationResult.fail("只允许执行 SELECT 查询");
        }
        // 检测禁止关键字
        if (FORBIDDEN_PATTERN.matcher(trimmed).find()) {
            return ValidationResult.fail("SQL 包含禁止的操作类型（仅允许 SELECT）");
        }
        // 强制添加 LIMIT（若未显式指定或指定值超过上限）
        String safeSql = enforceLimit(trimmed);
        return ValidationResult.pass(safeSql);
    }

    private String enforceLimit(String sql) {
        var limitMatcher = LIMIT_PATTERN.matcher(sql);
        if (limitMatcher.find()) {
            // 已有 LIMIT，检查是否超过上限
            var numMatcher = Pattern.compile("\\bLIMIT\\s+(\\d+)", Pattern.CASE_INSENSITIVE).matcher(sql);
            if (numMatcher.find()) {
                int limit = Integer.parseInt(numMatcher.group(1));
                if (limit > maxRows) {
                    return numMatcher.replaceAll("LIMIT " + maxRows);
                }
            }
            return sql;
        }
        // 没有 LIMIT，强制追加
        return sql + " LIMIT " + maxRows;
    }

    /**
     * 对结果集中的敏感字段进行脱敏。
     */
    public List<Map<String, Object>> maskSensitiveFields(List<String> columns, List<Map<String, Object>> rows) {
        if (rows == null || rows.isEmpty()) {
            return rows;
        }
        List<String> sensitiveColumns = new ArrayList<>();
        for (String col : columns) {
            if (col != null && SENSITIVE_FIELDS.contains(col.toLowerCase())) {
                sensitiveColumns.add(col);
            }
        }
        if (sensitiveColumns.isEmpty()) {
            return rows;
        }
        List<Map<String, Object>> masked = new ArrayList<>(rows.size());
        for (Map<String, Object> row : rows) {
            Map<String, Object> copy = new LinkedHashMap<>(row);
            for (String col : sensitiveColumns) {
                if (copy.containsKey(col) && copy.get(col) != null) {
                    copy.put(col, "***");
                }
            }
            masked.add(copy);
        }
        return masked;
    }

    public int getMaxRows() {
        return maxRows;
    }
}
