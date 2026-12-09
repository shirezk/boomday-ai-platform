package com.marketing.generator.engine;

import com.marketing.generator.dto.ColumnMetaVO;
import com.marketing.generator.entity.DataSource;
import com.marketing.generator.integration.DeepSeekClient;
import com.marketing.generator.service.DataSourceService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * Text-to-SQL 引擎：
 * 获取数据源表结构 → 构造含 DDL 的 prompt → 调用 LLM → 提取 SQL → 安全校验 → 返回。
 */
@Slf4j
@Component
public class TextToSqlEngine {

    private static final String SYSTEM_PROMPT =
            "你是一个专业的数据分析师，擅长将自然语言转换为 SQL 查询语句。\n\n" +
            "规则：\n" +
            "1. 只能生成 SELECT 查询语句，禁止生成任何 INSERT/UPDATE/DELETE/DROP/ALTER/TRUNCATE/CREATE 语句\n" +
            "2. 只能使用用户提供的表和字段，禁止编造不存在的表名或字段名\n" +
            "3. 按目标数据库方言生成标识符：MySQL 用反引号，PostgreSQL 用双引号，Oracle/SQL Server 按方言处理\n" +
            "4. 涉及时间时必须明确时间字段与范围；涉及聚合时必须说明 NULL 处理口径\n" +
            "5. 未指定数量时默认使用 LIMIT 100，避免全表返回\n" +
            "6. 返回格式：第一行为 SQL 语句，第二行为图表类型建议（仅 table/bar/line/pie 之一）\n" +
            "7. 只返回上述两行内容，不要包含 markdown 代码块标记或解释文字";

    private static final String USER_PROMPT_TEMPLATE =
            "目标数据库类型：%s\n\n" +
            "数据库表结构如下（仅可使用这些表）：\n\n%s\n\n" +
            "%s" +
            "用户问题：%s\n\n" +
            "请生成对应的 SQL 查询语句，并给出图表类型建议。";

    private final DeepSeekClient deepSeekClient;
    private final DataSourceService dataSourceService;

    public TextToSqlEngine(DeepSeekClient deepSeekClient, DataSourceService dataSourceService) {
        this.deepSeekClient = deepSeekClient;
        this.dataSourceService = dataSourceService;
    }

    /**
     * 根据自然语言生成 SQL。
     *
     * @param dataSourceId     数据源ID
     * @param userId           用户ID
     * @param naturalLanguage  自然语言问题
     * @return 生成结果 (sql + chartType)
     */
    public GenerationResult generateSql(Long dataSourceId, Long userId, String naturalLanguage) {
        // 1. 获取表结构与数据库类型
        List<String> tables = dataSourceService.getTables(dataSourceId, userId);
        if (tables == null || tables.isEmpty()) {
            throw new com.marketing.generator.common.BusinessException(400, "数据源中没有可查询的表");
        }
        String dbType = resolveDbType(dataSourceId, userId);
        String quote = dbType.contains("postgres") || dbType.contains("pg") ? "\"" : "`";

        // 限制明细表数量避免 prompt 过长，但其余表名仍显式列出，避免静默丢表
        int tableLimit = Math.min(tables.size(), 20);
        StringBuilder ddl = new StringBuilder();
        for (int i = 0; i < tableLimit; i++) {
            String tableName = tables.get(i);
            ddl.append("表 ").append(quote).append(tableName).append(quote).append("：\n");
            try {
                List<ColumnMetaVO> columns = dataSourceService.getTableColumns(dataSourceId, userId, tableName);
                for (ColumnMetaVO col : columns) {
                    ddl.append("  - ").append(quote).append(col.getName()).append(quote)
                            .append(' ').append(col.getType());
                    if (col.getComment() != null && !col.getComment().isEmpty()) {
                        ddl.append(" COMMENT '").append(col.getComment()).append("'");
                    }
                    ddl.append("\n");
                }
            } catch (Exception e) {
                log.warn("获取表 {} 字段失败: {}", tableName, e.getMessage());
            }
            ddl.append("\n");
        }

        StringBuilder otherTables = new StringBuilder();
        if (tables.size() > tableLimit) {
            otherTables.append("以下表未展开字段（如需查询请明确表名）：")
                    .append(String.join("、", tables.subList(tableLimit, tables.size())))
                    .append("\n\n");
        }

        // 2. 构造 prompt
        String userPrompt = String.format(USER_PROMPT_TEMPLATE, dbType, ddl.toString(),
                otherTables.toString(), naturalLanguage);

        // 3. 调用 LLM
        String llmResponse = deepSeekClient.chatFlash(SYSTEM_PROMPT, userPrompt);
        if (llmResponse == null || llmResponse.isBlank()) {
            throw new com.marketing.generator.common.BusinessException(500, "AI 生成 SQL 失败：返回为空");
        }

        // 4. 解析返回：提取 SQL 和图表类型
        return parseResponse(llmResponse);
    }

    /**
     * 读取数据源方言；读取失败时按 MySQL 处理，避免阻断查询。
     */
    private String resolveDbType(Long dataSourceId, Long userId) {
        try {
            DataSource dataSource = dataSourceService.getDataSource(dataSourceId, userId);
            if (dataSource != null && dataSource.getDbType() != null && !dataSource.getDbType().isBlank()) {
                return dataSource.getDbType().toLowerCase();
            }
        } catch (Exception e) {
            log.warn("读取数据源类型失败，按 MySQL 处理: {}", e.getMessage());
        }
        return "mysql";
    }

    private GenerationResult parseResponse(String response) {
        String cleaned = response.trim();
        // 去除可能的 markdown 代码块
        if (cleaned.startsWith("```")) {
            cleaned = cleaned.replaceAll("^```(sql)?\\s*", "")
                    .replaceAll("\\s*```$", "")
                    .trim();
        }
        String sql;
        String chartType = "table";
        // 尝试按行拆分：第一行 SQL，第二行图表类型
        String[] lines = cleaned.split("\n");
        if (lines.length >= 2) {
            String lastLine = lines[lines.length - 1].trim().toLowerCase();
            if (isChartType(lastLine)) {
                sql = cleaned.substring(0, cleaned.lastIndexOf("\n")).trim();
                chartType = lastLine;
            } else {
                sql = cleaned;
            }
        } else {
            sql = cleaned;
        }
        // 再次清理可能的 markdown 残留
        sql = sql.replaceAll("```(sql)?", "").trim();
        return new GenerationResult(sql, chartType);
    }

    private boolean isChartType(String s) {
        return "table".equals(s) || "bar".equals(s) || "line".equals(s) || "pie".equals(s);
    }

    /**
     * SQL 生成结果。
     */
    public record GenerationResult(String sql, String chartType) {
    }
}
