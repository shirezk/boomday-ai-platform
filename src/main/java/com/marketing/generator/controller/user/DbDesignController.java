package com.marketing.generator.controller.user;

import cn.hutool.json.JSONArray;
import cn.hutool.json.JSONObject;
import cn.hutool.json.JSONUtil;
import com.marketing.generator.common.BusinessException;
import com.marketing.generator.common.Result;
import com.marketing.generator.common.SecurityUtil;
import com.marketing.generator.dto.DbDesignRequest;
import com.marketing.generator.dto.GenerateResult;
import com.marketing.generator.dto.DbDesignResultVO;
import com.marketing.generator.dto.SqlOptimizeRequest;
import com.marketing.generator.dto.SqlOptimizeResultVO;
import com.marketing.generator.dto.SqlSecurityRequest;
import com.marketing.generator.dto.SqlSecurityResultVO;
import com.marketing.generator.engine.PromptPolicy;
import com.marketing.generator.integration.DeepSeekClient;
import com.marketing.generator.service.FeaturePointsService;
import com.marketing.generator.service.GenTaskService;
import com.marketing.generator.service.PointsService;
import com.marketing.generator.service.data.SqlOptimizeService;
import com.marketing.generator.service.data.SqlSecurityService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.extern.slf4j.Slf4j;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.ArrayList;
import java.util.List;

@Slf4j
@Tag(name = "数据库设计助手")
@SecurityRequirement(name = "Bearer JWT")
@RestController
@RequestMapping("/api/db-design")
public class DbDesignController {

    private static final String MODULE = "db_design";

    private final DeepSeekClient deepSeekClient;
    private final PointsService pointsService;
    private final FeaturePointsService featurePointsService;
    private final GenTaskService genTaskService;
    private final SqlOptimizeService sqlOptimizeService;
    private final SqlSecurityService sqlSecurityService;

    public DbDesignController(DeepSeekClient deepSeekClient, PointsService pointsService,
                              FeaturePointsService featurePointsService,
                              GenTaskService genTaskService,
                              SqlOptimizeService sqlOptimizeService,
                              SqlSecurityService sqlSecurityService) {
        this.deepSeekClient = deepSeekClient;
        this.pointsService = pointsService;
        this.featurePointsService = featurePointsService;
        this.genTaskService = genTaskService;
        this.sqlOptimizeService = sqlOptimizeService;
        this.sqlSecurityService = sqlSecurityService;
    }

    @Operation(summary = "生成数据库设计", description = "根据业务需求描述生成完整的数据库设计方案")
    @PostMapping("/generate")
    public Result<DbDesignResultVO> generate(@RequestBody DbDesignRequest req) {
        Long userId = requireUserId();
        if (req.getRequirement() == null || req.getRequirement().isBlank()) {
            throw new BusinessException(400, "requirement不能为空");
        }

        String featureCode = "db_design_generate";
        int cost = featurePointsService.getCost(featureCode);
        pointsService.deduct(userId, cost, null, DeepSeekClient.MODEL_PRO,
                "生成数据库设计: " + truncate(req.getRequirement(), 50), MODULE);
        Long taskId = genTaskService.createTask(userId, "db_design", "generate", featureCode, "生成数据库设计");

        String dbType = req.getDatabaseType() != null ? req.getDatabaseType() : "MySQL";

        String system = "你是一位资深数据库架构师。请根据业务需求生成完整的" + dbType + "数据库设计方案。\n" +
                "要求：\n" +
                "1. 先输出表清单与字段，再为每张表输出可直接执行的 ddl；ddl 必须符合 " + dbType + " 方言。\n" +
                "2. 表名与字段名使用小写下划线；时间字段统一 created_at / updated_at；必须给出索引依据。\n" +
                "3. content 只写 800 字以内的设计说明，不要重复完整 DDL；表较多时优先保证 tables 与 ddl 完整。\n" +
                "4. 明确字符集、主键、非空、默认值与外键约束；避免保留字作为表名或字段名。\n" +
                PromptPolicy.JSON_ONLY + "\n" +
                "{\n" +
                "  \"content\": \"设计说明（800字以内）\",\n" +
                "  \"tables\": [\n" +
                "    {\n" +
                "      \"name\": \"表名\",\n" +
                "      \"comment\": \"表注释\",\n" +
                "      \"columns\": [\n" +
                "        {\"name\": \"字段名\", \"type\": \"类型\", \"comment\": \"注释\", \"nullable\": false, \"defaultValue\": \"\", \"autoIncrement\": false}\n" +
                "      ],\n" +
                "      \"primaryKey\": \"主键\",\n" +
                "      \"indexes\": [\"索引1\"],\n" +
                "      \"foreignKeys\": [\"外键1\"],\n" +
                "      \"ddl\": \"CREATE TABLE ...;\"\n" +
                "    }\n" +
                "  ],\n" +
                "  \"erDiagramCode\": \"Mermaid ER图代码\",\n" +
                "  \"optimizationSuggestions\": \"优化建议\",\n" +
                "  \"securityIssues\": \"安全注意事项\"\n" +
                "}";

        String user = "数据库类型：" + dbType + "\n业务需求：\n" + req.getRequirement();

        String content = chatDbDesignOrThrow(system, user, "生成数据库设计");
        genTaskService.markSuccess(taskId, GenerateResult.builder().content(content).build());
        return Result.success(parseDbDesignResult(content));
    }

    @Operation(summary = "SQL优化", description = "输入SQL语句，给出优化建议")
    @PostMapping("/optimize")
    public Result<DbDesignResultVO> optimizeSql(@RequestBody DbDesignRequest req) {
        Long userId = requireUserId();
        if (req.getSql() == null || req.getSql().isBlank()) {
            throw new BusinessException(400, "sql不能为空");
        }

        // 复用积分配置中已登记的 SQL 优化功能码，避免使用未配置的编码导致 0 扣费且页面显示未开放
        String featureCode = "data_optimize";
        int cost = featurePointsService.getCost(featureCode);
        pointsService.deduct(userId, cost, null, DeepSeekClient.MODEL_PRO,
                "SQL优化: " + truncate(req.getSql(), 50), MODULE);
        Long taskId = genTaskService.createTask(userId, "db_design", "optimize", featureCode, "SQL优化");

        // 与 SQL 工具页共用同一套优化提示词与解析逻辑，页面只切换结果视图
        SqlOptimizeRequest sqlRequest = new SqlOptimizeRequest();
        sqlRequest.setSql(req.getSql());
        sqlRequest.setDbType(normalizeDbType(req.getDatabaseType()));
        SqlOptimizeResultVO optimizeResult = sqlOptimizeService.optimize(sqlRequest);

        DbDesignResultVO result = toDbDesignResult(optimizeResult);
        genTaskService.markSuccess(taskId, GenerateResult.builder().content(result.getContent()).build());
        return Result.success(result);
    }

    @Operation(summary = "SQL安全审查", description = "检测SQL注入、权限问题等安全隐患")
    @PostMapping("/security-review")
    public Result<DbDesignResultVO> securityReview(@RequestBody DbDesignRequest req) {
        Long userId = requireUserId();
        if (req.getSql() == null || req.getSql().isBlank()) {
            throw new BusinessException(400, "sql不能为空");
        }

        // 复用积分配置中已登记的 SQL 安全审计功能码，与 SQL 工具页保持同一计费口径
        String featureCode = "data_security_audit";
        int cost = featurePointsService.getCost(featureCode);
        pointsService.deduct(userId, cost, null, DeepSeekClient.MODEL_PRO,
                "SQL安全审查: " + truncate(req.getSql(), 50), MODULE);
        Long taskId = genTaskService.createTask(userId, "db_design", "security_review", featureCode, "SQL安全审查");

        // 与 SQL 工具页共用同一套安全审计提示词，避免两处口径漂移
        SqlSecurityRequest sqlRequest = new SqlSecurityRequest();
        sqlRequest.setSql(req.getSql());
        sqlRequest.setDbType(normalizeDbType(req.getDatabaseType()));
        SqlSecurityResultVO securityResult = sqlSecurityService.audit(sqlRequest);

        DbDesignResultVO result = toDbDesignResult(securityResult);
        genTaskService.markSuccess(taskId, GenerateResult.builder().content(result.getContent()).build());
        return Result.success(result);
    }

    private DbDesignResultVO toDbDesignResult(SqlOptimizeResultVO optimize) {
        StringBuilder content = new StringBuilder();
        content.append("## 优化后 SQL\n\n```sql\n")
                .append(optimize.getOptimizedSql() == null ? "" : optimize.getOptimizedSql())
                .append("\n```\n\n");
        if (optimize.getExecutionPlanAnalysis() != null && !optimize.getExecutionPlanAnalysis().isBlank()) {
            content.append("## 执行计划分析\n\n").append(optimize.getExecutionPlanAnalysis()).append("\n\n");
        }
        StringBuilder suggestions = new StringBuilder();
        if (optimize.getTips() != null) {
            for (SqlOptimizeResultVO.OptimizationTip tip : optimize.getTips()) {
                suggestions.append("- [").append(tip.getLevel()).append("] ")
                        .append(tip.getTitle()).append("：").append(tip.getDescription()).append("\n");
                if (tip.getBefore() != null && tip.getAfter() != null) {
                    suggestions.append("  - 优化前：").append(tip.getBefore()).append("\n")
                            .append("  - 优化后：").append(tip.getAfter()).append("\n");
                }
            }
        }
        if (optimize.getIndexSuggestions() != null) {
            for (SqlOptimizeResultVO.IndexSuggestion index : optimize.getIndexSuggestions()) {
                suggestions.append("- 索引建议：").append(index.getTableName()).append("(")
                        .append(index.getColumns()).append(")，").append(index.getReason()).append("\n");
            }
        }
        return DbDesignResultVO.builder()
                .content(content.toString().trim())
                .tables(new ArrayList<>())
                .erDiagramCode("")
                .optimizationSuggestions(suggestions.toString().trim())
                .securityIssues("")
                .build();
    }

    private DbDesignResultVO toDbDesignResult(SqlSecurityResultVO security) {
        StringBuilder content = new StringBuilder();
        content.append("## 安全结论\n\n")
                .append("是否安全：").append(Boolean.TRUE.equals(security.getIsSafe()) ? "是" : "否")
                .append("；风险等级：").append(security.getRiskLevel())
                .append("；风险评分：").append(security.getRiskScore()).append("\n\n");
        if (security.getSafeSql() != null && !security.getSafeSql().isBlank()) {
            content.append("## 安全修复后 SQL\n\n```sql\n").append(security.getSafeSql()).append("\n```\n\n");
        }
        StringBuilder issues = new StringBuilder();
        if (security.getRisks() != null) {
            for (SqlSecurityResultVO.SecurityRisk risk : security.getRisks()) {
                issues.append("- [").append(risk.getLevel()).append("] ")
                        .append(risk.getName()).append("：").append(risk.getDescription())
                        .append("（位置：").append(risk.getLocation()).append("）\n")
                        .append("  - 修复建议：").append(risk.getFixSuggestion()).append("\n");
            }
        }
        String suggestions = security.getSuggestions() == null ? ""
                : String.join("\n- ", security.getSuggestions());
        return DbDesignResultVO.builder()
                .content(content.toString().trim())
                .tables(new ArrayList<>())
                .erDiagramCode("")
                .securityIssues(issues.toString().trim())
                .optimizationSuggestions(suggestions.isBlank() ? "" : "- " + suggestions)
                .build();
    }

    private String normalizeDbType(String dbType) {
        return dbType == null || dbType.isBlank() ? "mysql" : dbType.toLowerCase();
    }

    private DbDesignResultVO parseDbDesignResult(String content) {
        try {
            JSONObject json = JSONUtil.parseObj(content);

            List<DbDesignResultVO.Table> tables = new ArrayList<>();
            JSONArray tablesArray = json.getJSONArray("tables");
            if (tablesArray != null) {
                for (Object obj : tablesArray) {
                    JSONObject tableObj = JSONUtil.parseObj(obj);

                    List<DbDesignResultVO.Column> columns = new ArrayList<>();
                    JSONArray columnsArray = tableObj.getJSONArray("columns");
                    if (columnsArray != null) {
                        for (Object colObj : columnsArray) {
                            JSONObject col = JSONUtil.parseObj(colObj);
                            columns.add(DbDesignResultVO.Column.builder()
                                    .name(col.getStr("name"))
                                    .type(col.getStr("type"))
                                    .comment(col.getStr("comment"))
                                    .nullable(col.getBool("nullable", false))
                                    .defaultValue(col.getStr("defaultValue", ""))
                                    .autoIncrement(col.getBool("autoIncrement", false))
                                    .build());
                        }
                    }

                    List<String> indexes = new ArrayList<>();
                    JSONArray indexesArray = tableObj.getJSONArray("indexes");
                    if (indexesArray != null) {
                        indexesArray.forEach(i -> indexes.add(i.toString()));
                    }

                    List<String> foreignKeys = new ArrayList<>();
                    JSONArray fksArray = tableObj.getJSONArray("foreignKeys");
                    if (fksArray != null) {
                        fksArray.forEach(fk -> foreignKeys.add(fk.toString()));
                    }

                    tables.add(DbDesignResultVO.Table.builder()
                            .name(tableObj.getStr("name"))
                            .comment(tableObj.getStr("comment"))
                            .columns(columns)
                            .primaryKey(tableObj.getStr("primaryKey"))
                            .indexes(indexes)
                            .foreignKeys(foreignKeys)
                            .ddl(tableObj.getStr("ddl", ""))
                            .build());
                }
            }

            return DbDesignResultVO.builder()
                    .content(json.getStr("content", ""))
                    .tables(tables)
                    .erDiagramCode(json.getStr("erDiagramCode", ""))
                    .optimizationSuggestions(json.getStr("optimizationSuggestions", ""))
                    .securityIssues(json.getStr("securityIssues", ""))
                    .build();
        } catch (Exception e) {
            log.warn("解析数据库设计结果失败，返回原始内容: {}", e.getMessage());
            return DbDesignResultVO.builder()
                    .content(content)
                    .tables(new ArrayList<>())
                    .erDiagramCode("")
                    .optimizationSuggestions("")
                    .securityIssues("")
                    .build();
        }
    }

    private Long requireUserId() {
        Long userId = SecurityUtil.currentUserId();
        if (userId == null) {
            throw new BusinessException(401, "请先登录");
        }
        return userId;
    }

    private String chatOrThrow(String system, String user, String action, boolean usePro) {
        try {
            return usePro ? deepSeekClient.chatPro(system, user) : deepSeekClient.chatFlash(system, user);
        } catch (Exception e) {
            log.error("{}失败: {}", action, e.getMessage(), e);
            throw new BusinessException(500, action + "失败: " + e.getMessage());
        }
    }

    /** 数据库设计输出较长，限制 8192 tokens 并关闭思考，避免请求超时或截断 */
    private String chatDbDesignOrThrow(String system, String user, String action) {
        try {
            return deepSeekClient.chatFast(system, user, 8192);
        } catch (Exception e) {
            log.error("{}失败: {}", action, e.getMessage(), e);
            throw new BusinessException(500, action + "失败: " + e.getMessage());
        }
    }

    private String truncate(String str, int len) {
        if (str == null) return "";
        return str.length() > len ? str.substring(0, len) + "..." : str;
    }
}
