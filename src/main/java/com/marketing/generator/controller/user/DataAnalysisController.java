package com.marketing.generator.controller.user;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.marketing.generator.common.BusinessException;
import com.marketing.generator.common.Result;
import com.marketing.generator.common.SecurityUtil;
import cn.hutool.json.JSONUtil;
import com.marketing.generator.dto.ColumnMetaVO;
import com.marketing.generator.dto.GenerateResult;
import com.marketing.generator.dto.NaturalLanguageQueryRequest;
import com.marketing.generator.dto.NaturalLanguageQueryResultVO;
import com.marketing.generator.dto.QueryResultVO;
import com.marketing.generator.dto.ReportUpdateRequest;
import com.marketing.generator.dto.SqlExecuteRequest;
import com.marketing.generator.dto.SqlOptimizeRequest;
import com.marketing.generator.dto.SqlOptimizeResultVO;
import com.marketing.generator.dto.SqlSecurityRequest;
import com.marketing.generator.dto.SqlSecurityResultVO;
import com.marketing.generator.engine.TextToSqlEngine;
import com.marketing.generator.entity.DataQuery;
import com.marketing.generator.entity.DataSource;
import com.marketing.generator.mapper.DataQueryMapper;
import com.marketing.generator.service.DataSourceService;
import com.marketing.generator.service.FeaturePointsService;
import com.marketing.generator.service.GenTaskService;
import com.marketing.generator.service.MembershipBenefitService;
import com.marketing.generator.service.PointsService;
import com.marketing.generator.service.data.SqlOptimizeService;
import com.marketing.generator.service.data.SqlSecurityService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDateTime;
import java.util.List;

@Tag(name = "AI数据分析")
@RestController
@RequestMapping("/api/data")
@SecurityRequirement(name = "Bearer JWT")
public class DataAnalysisController {

    private final DataSourceService dataSourceService;
    private final TextToSqlEngine textToSqlEngine;
    private final DataQueryMapper dataQueryMapper;
    private final SqlOptimizeService sqlOptimizeService;
    private final SqlSecurityService sqlSecurityService;
    private final FeaturePointsService featurePointsService;
    private final PointsService pointsService;
    private final GenTaskService genTaskService;
    private final MembershipBenefitService membershipBenefitService;

    public DataAnalysisController(DataSourceService dataSourceService,
                                 TextToSqlEngine textToSqlEngine,
                                 DataQueryMapper dataQueryMapper,
                                 SqlOptimizeService sqlOptimizeService,
                                 SqlSecurityService sqlSecurityService,
                                 FeaturePointsService featurePointsService,
                                 PointsService pointsService,
                                 GenTaskService genTaskService,
                                 MembershipBenefitService membershipBenefitService) {
        this.dataSourceService = dataSourceService;
        this.textToSqlEngine = textToSqlEngine;
        this.dataQueryMapper = dataQueryMapper;
        this.sqlOptimizeService = sqlOptimizeService;
        this.sqlSecurityService = sqlSecurityService;
        this.featurePointsService = featurePointsService;
        this.pointsService = pointsService;
        this.genTaskService = genTaskService;
        this.membershipBenefitService = membershipBenefitService;
    }

    /* ============================================================
     * 数据源管理
     * ========================================================== */

    @Operation(summary = "创建数据源")
    @PostMapping("/sources")
    public Result<DataSource> createSource(@RequestBody DataSource source) {
        Long userId = requireUserId();
        source.setUserId(userId);
        return Result.success(dataSourceService.createDataSource(source));
    }

    @Operation(summary = "数据源列表")
    @GetMapping("/sources")
    public Result<List<DataSource>> listSources() {
        Long userId = requireUserId();
        return Result.success(dataSourceService.listDataSources(userId));
    }

    @Operation(summary = "更新数据源")
    @PutMapping("/sources/{id}")
    public Result<DataSource> updateSource(@PathVariable Long id, @RequestBody DataSource source) {
        Long userId = requireUserId();
        dataSourceService.getDataSourceOwned(id, userId);
        source.setId(id);
        source.setUserId(userId);
        return Result.success(dataSourceService.updateDataSource(source));
    }

    @Operation(summary = "删除数据源")
    @DeleteMapping("/sources/{id}")
    public Result<Void> deleteSource(@PathVariable Long id) {
        Long userId = requireUserId();
        dataSourceService.getDataSourceOwned(id, userId);
        // 删除前检查报表引用，避免已保存报表因数据源丢失而无法执行
        Long reportRefs = dataQueryMapper.selectCount(new LambdaQueryWrapper<DataQuery>()
                .eq(DataQuery::getUserId, userId)
                .eq(DataQuery::getDataSourceId, id)
                .eq(DataQuery::getIsSavedReport, 1));
        if (reportRefs != null && reportRefs > 0) {
            throw new BusinessException(400,
                    "该数据源被 " + reportRefs + " 个报表引用，请先删除相关报表后再删除数据源");
        }
        dataSourceService.deleteDataSource(id, userId);
        return Result.success();
    }

    @Operation(summary = "测试数据源连接")
    @PostMapping("/sources/{id}/test")
    public Result<Boolean> testConnection(@PathVariable Long id) {
        Long userId = requireUserId();
        boolean ok = dataSourceService.testConnection(id, userId);
        return Result.success(ok);
    }

    @Operation(summary = "获取数据源表列表")
    @GetMapping("/sources/{id}/tables")
    public Result<List<String>> getTables(@PathVariable Long id) {
        Long userId = requireUserId();
        return Result.success(dataSourceService.getTables(id, userId));
    }

    @Operation(summary = "获取表字段元数据")
    @GetMapping("/sources/{id}/tables/{tableName}/columns")
    public Result<List<ColumnMetaVO>> getTableColumns(@PathVariable Long id,
                                                      @PathVariable String tableName) {
        Long userId = requireUserId();
        return Result.success(dataSourceService.getTableColumns(id, userId, tableName));
    }

    /* ============================================================
     * 自然语言查询 / SQL 执行
     * ========================================================== */

    @Operation(summary = "自然语言查询", description = "根据自然语言生成 SQL 并执行，返回结果与图表建议")
    @PostMapping("/query")
    public Result<NaturalLanguageQueryResultVO> naturalLanguageQuery(
            @RequestBody @Valid NaturalLanguageQueryRequest req) {
        Long userId = requireUserId();

        String featureCode = "data_query";
        membershipBenefitService.requireFeature(userId, featureCode);
        int cost = featurePointsService.getCost(featureCode);
        if (cost > 0) {
            pointsService.deduct(userId, cost, null, null, "自然语言查询", featureCode);
        }

        // 1. 生成 SQL
        TextToSqlEngine.GenerationResult gen =
                textToSqlEngine.generateSql(req.getDataSourceId(), userId, req.getNaturalLanguage());

        // 2. 执行 SQL
        QueryResultVO queryResult =
                dataSourceService.executeQuery(req.getDataSourceId(), userId, gen.sql());

        // 3. 组装结果
        NaturalLanguageQueryResultVO vo = new NaturalLanguageQueryResultVO();
        vo.setSql(gen.sql());
        vo.setColumns(queryResult.getColumns());
        vo.setRows(queryResult.getRows());
        vo.setRowCount(queryResult.getRowCount());
        vo.setDurationMs(queryResult.getDurationMs());
        vo.setChartType(gen.chartType());

        Long taskId = genTaskService.createTask(userId, "data", "natural_language_query", featureCode, "自然语言查询");

        // 4. 保存查询历史
        DataQuery record = new DataQuery();
        record.setUserId(userId);
        record.setDataSourceId(req.getDataSourceId());
        record.setName(req.getName() != null ? req.getName() : truncate(req.getNaturalLanguage(), 50));
        record.setNaturalLanguage(req.getNaturalLanguage());
        record.setSqlContent(gen.sql());
        record.setChartType(gen.chartType());
        record.setIsSavedReport(Boolean.TRUE.equals(req.getSaveReport()) ? 1 : 0);
        record.setLastRunTime(LocalDateTime.now());
        record.setStatus("active");
        record.setCreateTime(LocalDateTime.now());
        record.setUpdateTime(LocalDateTime.now());
        dataQueryMapper.insert(record);
        vo.setQueryId(record.getId());

        genTaskService.markSuccess(taskId, GenerateResult.builder()
                .content(JSONUtil.toJsonStr(vo)).build());
        return Result.success(vo);
    }

    @Operation(summary = "直接执行SQL", description = "在指定数据源上执行 SELECT SQL（经安全校验），并记录查询历史")
    @PostMapping("/query/sql")
    public Result<QueryResultVO> executeSql(@RequestBody @Valid SqlExecuteRequest req) {
        Long userId = requireUserId();

        // 手写 SQL 执行与 SQL 优化共用 data_optimize 权限并计费
        String featureCode = "data_optimize";
        membershipBenefitService.requireFeature(userId, featureCode);
        int cost = featurePointsService.getCost(featureCode);
        int actualCost = 0;
        if (cost > 0) {
            actualCost = pointsService.deductWithActual(userId, cost, null, null, "手写SQL执行", featureCode);
        }
        Long taskId = genTaskService.createTask(userId, "data", "sql_execute", featureCode, "手写SQL执行");
        try {
            QueryResultVO result = dataSourceService.executeQuery(
                    req.getDataSourceId(), userId, req.getSql());

            // 保存查询历史，返回 queryId 以便前端直接调用“保存为报表”接口
            DataQuery record = new DataQuery();
            record.setUserId(userId);
            record.setDataSourceId(req.getDataSourceId());
            record.setName(req.getName() != null && !req.getName().isBlank()
                    ? req.getName() : "手动SQL查询");
            record.setSqlContent(req.getSql());
            record.setChartType("table");
            record.setIsSavedReport(Boolean.TRUE.equals(req.getSaveReport()) ? 1 : 0);
            record.setLastRunTime(LocalDateTime.now());
            record.setStatus("active");
            record.setCreateTime(LocalDateTime.now());
            record.setUpdateTime(LocalDateTime.now());
            dataQueryMapper.insert(record);
            result.setQueryId(record.getId());
            genTaskService.markSuccess(taskId, GenerateResult.builder()
                    .content(JSONUtil.toJsonStr(result)).build());
            return Result.success(result);
        } catch (RuntimeException e) {
            // 执行失败：按实扣积分退款，并把任务标记为失败终态
            if (actualCost > 0) {
                pointsService.recharge(userId, actualCost, "生成失败退还积分", null, featureCode);
            }
            genTaskService.markFailed(taskId, e.getMessage());
            throw e;
        }
    }

    /* ============================================================
     * SQL 优化
     * ========================================================== */

    @Operation(summary = "SQL优化", description = "分析并优化SQL语句，提供性能提升建议和索引建议")
    @PostMapping("/optimize")
    public Result<SqlOptimizeResultVO> optimizeSql(@RequestBody @Valid SqlOptimizeRequest req) {
        Long userId = requireUserId();
        String featureCode = "data_optimize";
        membershipBenefitService.requireFeature(userId, featureCode);
        int cost = featurePointsService.getCost(featureCode);
        if (cost > 0) {
            pointsService.deduct(userId, cost, null, null, "SQL优化", featureCode);
        }
        Long taskId = genTaskService.createTask(userId, "data", "sql_optimize", featureCode, "SQL优化");
        SqlOptimizeResultVO result = sqlOptimizeService.optimize(req);
        genTaskService.markSuccess(taskId, GenerateResult.builder()
                .content(JSONUtil.toJsonStr(result)).build());
        return Result.success(result);
    }

    /* ============================================================
     * SQL 安全审计
     * ========================================================== */

    @Operation(summary = "SQL安全审计", description = "检测SQL语句的安全风险，包括SQL注入、数据泄露等")
    @PostMapping("/security/audit")
    public Result<SqlSecurityResultVO> auditSql(@RequestBody @Valid SqlSecurityRequest req) {
        Long userId = requireUserId();
        String featureCode = "data_security_audit";
        membershipBenefitService.requireFeature(userId, featureCode);
        int cost = featurePointsService.getCost(featureCode);
        if (cost > 0) {
            pointsService.deduct(userId, cost, null, null, "SQL安全审计", featureCode);
        }
        Long taskId = genTaskService.createTask(userId, "data", "sql_security_audit", featureCode, "SQL安全审计");
        SqlSecurityResultVO result = sqlSecurityService.audit(req);
        genTaskService.markSuccess(taskId, GenerateResult.builder()
                .content(JSONUtil.toJsonStr(result)).build());
        return Result.success(result);
    }

    /* ============================================================
     * 查询历史
     * ========================================================== */

    @Operation(summary = "查询历史列表")
    @GetMapping("/queries")
    public Result<Page<DataQuery>> listQueries(
            @RequestParam(defaultValue = "1") long current,
            @RequestParam(defaultValue = "10") long size) {
        Long userId = requireUserId();
        Page<DataQuery> page = new Page<>(current, size);
        LambdaQueryWrapper<DataQuery> wrapper = new LambdaQueryWrapper<DataQuery>()
                .eq(DataQuery::getUserId, userId)
                .orderByDesc(DataQuery::getId);
        return Result.success(dataQueryMapper.selectPage(page, wrapper));
    }

    @Operation(summary = "保存为报表", description = "将查询记录标记为报表")
    @PostMapping("/queries/{id}/save-report")
    public Result<Void> saveAsReport(@PathVariable Long id,
                                     @RequestParam(required = false) String name) {
        Long userId = requireUserId();
        DataQuery existing = dataQueryMapper.selectById(id);
        if (existing == null || !existing.getUserId().equals(userId)) {
            throw new BusinessException(404, "查询记录不存在");
        }
        DataQuery update = new DataQuery();
        update.setId(id);
        update.setIsSavedReport(1);
        if (name != null && !name.isBlank()) {
            update.setName(name);
        }
        update.setUpdateTime(LocalDateTime.now());
        dataQueryMapper.updateById(update);
        return Result.success();
    }

    /* ============================================================
     * 报表管理
     * ========================================================== */

    @Operation(summary = "报表列表")
    @GetMapping("/reports")
    public Result<Page<DataQuery>> listReports(
            @RequestParam(defaultValue = "1") long current,
            @RequestParam(defaultValue = "12") long size) {
        Long userId = requireUserId();
        Page<DataQuery> page = new Page<>(current, size);
        LambdaQueryWrapper<DataQuery> wrapper = new LambdaQueryWrapper<DataQuery>()
                .eq(DataQuery::getUserId, userId)
                .eq(DataQuery::getIsSavedReport, 1)
                .orderByDesc(DataQuery::getId);
        return Result.success(dataQueryMapper.selectPage(page, wrapper));
    }

    @Operation(summary = "更新报表", description = "更新报表名称、图表类型、AI洞察、刷新间隔等")
    @PutMapping("/reports/{id}")
    public Result<Void> updateReport(@PathVariable Long id,
                                     @RequestBody ReportUpdateRequest req) {
        Long userId = requireUserId();
        DataQuery existing = dataQueryMapper.selectById(id);
        if (existing == null || !existing.getUserId().equals(userId)) {
            throw new BusinessException(404, "报表不存在");
        }
        DataQuery update = new DataQuery();
        update.setId(id);
        if (req.getName() != null) update.setName(req.getName());
        if (req.getDescription() != null) update.setDescription(req.getDescription());
        if (req.getChartType() != null) update.setChartType(req.getChartType());
        if (req.getAiInsight() != null) update.setAiInsight(req.getAiInsight());
        update.setRefreshIntervalMinutes(req.getRefreshIntervalMinutes());
        update.setUpdateTime(LocalDateTime.now());
        dataQueryMapper.updateById(update);
        return Result.success();
    }

    @Operation(summary = "删除报表", description = "删除查询记录(同时取消报表标记)")
    @DeleteMapping("/reports/{id}")
    public Result<Void> deleteReport(@PathVariable Long id) {
        Long userId = requireUserId();
        DataQuery existing = dataQueryMapper.selectById(id);
        if (existing == null || !existing.getUserId().equals(userId)) {
            throw new BusinessException(404, "报表不存在");
        }
        dataQueryMapper.deleteById(id);
        return Result.success();
    }

    @Operation(summary = "执行报表查询", description = "根据报表中保存的 SQL 重新执行并返回结果")
    @PostMapping("/reports/{id}/run")
    public Result<QueryResultVO> runReport(@PathVariable Long id) {
        Long userId = requireUserId();
        DataQuery report = dataQueryMapper.selectById(id);
        if (report == null || !report.getUserId().equals(userId)) {
            throw new BusinessException(404, "报表不存在");
        }
        if (report.getSqlContent() == null || report.getSqlContent().isBlank()) {
            throw new BusinessException(400, "报表未配置 SQL");
        }
        QueryResultVO result = dataSourceService.executeQuery(
                report.getDataSourceId(), userId, report.getSqlContent());
        // 更新执行时间
        DataQuery update = new DataQuery();
        update.setId(id);
        update.setLastRunTime(LocalDateTime.now());
        update.setUpdateTime(LocalDateTime.now());
        dataQueryMapper.updateById(update);
        return Result.success(result);
    }

    private Long requireUserId() {
        Long userId = SecurityUtil.currentUserId();
        if (userId == null) {
            throw new BusinessException(401, "未登录");
        }
        return userId;
    }

    private static String truncate(String s, int max) {
        if (s == null) return "";
        return s.length() > max ? s.substring(0, max) + "..." : s;
    }
}
