package com.marketing.generator.service.impl;

import com.marketing.generator.common.AesUtil;
import com.marketing.generator.common.BusinessException;
import com.marketing.generator.dto.ColumnMetaVO;
import com.marketing.generator.dto.QueryResultVO;
import com.marketing.generator.engine.SqlSafetyInterceptor;
import com.marketing.generator.entity.DataSource;
import com.marketing.generator.mapper.DataSourceMapper;
import com.marketing.generator.service.DataSourceService;
import com.zaxxer.hikari.HikariConfig;
import com.zaxxer.hikari.HikariDataSource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.ResultSetMetaData;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Slf4j
@Service
public class DataSourceServiceImpl implements DataSourceService {

    private final DataSourceMapper dataSourceMapper;
    private final AesUtil aesUtil;
    private final SqlSafetyInterceptor sqlSafetyInterceptor;

    public DataSourceServiceImpl(DataSourceMapper dataSourceMapper,
                                 AesUtil aesUtil,
                                 SqlSafetyInterceptor sqlSafetyInterceptor) {
        this.dataSourceMapper = dataSourceMapper;
        this.aesUtil = aesUtil;
        this.sqlSafetyInterceptor = sqlSafetyInterceptor;
    }

    @Override
    public DataSource createDataSource(DataSource dataSource) {
        if (dataSource.getPassword() != null && !dataSource.getPassword().isEmpty()) {
            dataSource.setPassword(aesUtil.encrypt(dataSource.getPassword()));
        }
        if (dataSource.getStatus() == null) {
            dataSource.setStatus("active");
        }
        dataSource.setCreateTime(LocalDateTime.now());
        dataSource.setUpdateTime(LocalDateTime.now());
        dataSourceMapper.insert(dataSource);
        dataSource.setPassword(null);
        return dataSource;
    }

    @Override
    public DataSource getDataSource(Long id, Long userId) {
        DataSource ds = dataSourceMapper.selectById(id);
        if (ds == null) {
            throw new BusinessException(404, "数据源不存在");
        }
        if (userId != null && !ds.getUserId().equals(userId)) {
            throw new BusinessException(403, "无权访问该数据源");
        }
        return ds;
    }

    @Override
    public DataSource getDataSourceOwned(Long id, Long userId) {
        return getDataSource(id, userId);
    }

    @Override
    public List<DataSource> listDataSources(Long userId) {
        return dataSourceMapper.selectList(
                new com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper<DataSource>()
                        .eq(DataSource::getUserId, userId)
                        .orderByDesc(DataSource::getId));
    }

    @Override
    public DataSource updateDataSource(DataSource dataSource) {
        DataSource existing = dataSourceMapper.selectById(dataSource.getId());
        if (existing == null) {
            throw new BusinessException(404, "数据源不存在");
        }
        // 密码为空则不更新
        if (dataSource.getPassword() == null || dataSource.getPassword().isEmpty()) {
            dataSource.setPassword(null);
        } else {
            dataSource.setPassword(aesUtil.encrypt(dataSource.getPassword()));
        }
        dataSource.setUpdateTime(LocalDateTime.now());
        dataSourceMapper.updateById(dataSource);
        return dataSourceMapper.selectById(dataSource.getId());
    }

    @Override
    public void deleteDataSource(Long id, Long userId) {
        getDataSource(id, userId);
        dataSourceMapper.deleteById(id);
    }

    @Override
    public boolean testConnection(Long id, Long userId) {
        DataSource ds = getDataSource(id, userId);
        boolean ok = false;
        HikariDataSource hds = null;
        try {
            hds = buildHikariDataSource(ds);
            try (Connection conn = hds.getConnection()) {
                ok = conn.isValid(5);
            }
        } catch (Exception e) {
            log.warn("测试数据源连接失败 id={}: {}", id, e.getMessage());
            ok = false;
        } finally {
            closeQuietly(hds);
        }
        // 更新测试状态
        DataSource update = new DataSource();
        update.setId(id);
        update.setLastTestTime(LocalDateTime.now());
        update.setLastTestStatus(ok ? "success" : "failed");
        update.setUpdateTime(LocalDateTime.now());
        dataSourceMapper.updateById(update);
        return ok;
    }

    @Override
    public List<String> getTables(Long id, Long userId) {
        DataSource ds = getDataSource(id, userId);
        List<String> tables = new ArrayList<>();
        HikariDataSource hds = null;
        Connection conn = null;
        try {
            hds = buildHikariDataSource(ds);
            conn = hds.getConnection();
            String catalog = conn.getCatalog();
            String schema = "mysql".equalsIgnoreCase(ds.getDbType()) ? catalog : "public";
            try (ResultSet rs = conn.getMetaData().getTables(catalog, schema, "%",
                    new String[]{"TABLE"})) {
                while (rs.next()) {
                    tables.add(rs.getString("TABLE_NAME"));
                }
            }
        } catch (SQLException e) {
            throw new BusinessException(500, "获取表列表失败: " + e.getMessage());
        } finally {
            closeQuietly(conn);
            closeQuietly(hds);
        }
        return tables;
    }

    @Override
    public List<ColumnMetaVO> getTableColumns(Long id, Long userId, String tableName) {
        DataSource ds = getDataSource(id, userId);
        List<ColumnMetaVO> columns = new ArrayList<>();
        HikariDataSource hds = null;
        Connection conn = null;
        try {
            hds = buildHikariDataSource(ds);
            conn = hds.getConnection();
            String catalog = conn.getCatalog();
            String schema = "mysql".equalsIgnoreCase(ds.getDbType()) ? catalog : "public";
            try (ResultSet rs = conn.getMetaData().getColumns(catalog, schema, tableName, "%")) {
                while (rs.next()) {
                    ColumnMetaVO col = new ColumnMetaVO();
                    col.setName(rs.getString("COLUMN_NAME"));
                    col.setType(rs.getString("TYPE_NAME"));
                    col.setComment(rs.getString("REMARKS"));
                    columns.add(col);
                }
            }
        } catch (SQLException e) {
            throw new BusinessException(500, "获取表字段失败: " + e.getMessage());
        } finally {
            closeQuietly(conn);
            closeQuietly(hds);
        }
        return columns;
    }

    @Override
    public QueryResultVO executeQuery(Long id, Long userId, String sql) {
        // 安全校验
        var validation = sqlSafetyInterceptor.validate(sql);
        if (!validation.isPassed()) {
            throw new BusinessException(400, "SQL 安全校验未通过: " + validation.getReason());
        }
        String safeSql = validation.getSafeSql();

        DataSource ds = getDataSource(id, userId);
        List<String> columns = new ArrayList<>();
        List<Map<String, Object>> rows = new ArrayList<>();
        HikariDataSource hds = null;
        Connection conn = null;
        long start = System.currentTimeMillis();
        try {
            hds = buildHikariDataSource(ds);
            conn = hds.getConnection();
            try (Statement stmt = conn.createStatement()) {
                stmt.setFetchSize(Math.min(sqlSafetyInterceptor.getMaxRows(), 1000));
                try (ResultSet rs = stmt.executeQuery(safeSql)) {
                    ResultSetMetaData meta = rs.getMetaData();
                    int colCount = meta.getColumnCount();
                    for (int i = 1; i <= colCount; i++) {
                        columns.add(meta.getColumnLabel(i));
                    }
                    while (rs.next()) {
                        Map<String, Object> row = new LinkedHashMap<>();
                        for (int i = 1; i <= colCount; i++) {
                            Object val = rs.getObject(i);
                            row.put(columns.get(i - 1), val);
                        }
                        rows.add(row);
                    }
                }
            }
        } catch (SQLException e) {
            throw new BusinessException(500, "SQL 执行失败: " + e.getMessage());
        } finally {
            closeQuietly(conn);
            closeQuietly(hds);
        }
        long duration = System.currentTimeMillis() - start;
        // 敏感字段脱敏
        rows = sqlSafetyInterceptor.maskSensitiveFields(columns, rows);
        return new QueryResultVO(columns, rows, duration);
    }

    private HikariDataSource buildHikariDataSource(DataSource ds) {
        HikariConfig cfg = new HikariConfig();
        cfg.setJdbcUrl(buildJdbcUrl(ds));
        cfg.setUsername(ds.getUsername());
        cfg.setPassword(aesUtil.decrypt(ds.getPassword()));
        cfg.setDriverClassName(resolveDriver(ds.getDbType()));
        cfg.setMaximumPoolSize(2);
        cfg.setMinimumIdle(0);
        cfg.setConnectionTimeout(10000);
        cfg.setIdleTimeout(30000);
        cfg.setMaxLifetime(60000);
        cfg.setPoolName("data-analysis-" + ds.getId());
        return new HikariDataSource(cfg);
    }

    private String buildJdbcUrl(DataSource ds) {
        String dbType = ds.getDbType() == null ? "mysql" : ds.getDbType().toLowerCase();
        if ("postgresql".equals(dbType) || "postgres".equals(dbType)) {
            return String.format("jdbc:postgresql://%s:%d/%s", ds.getHost(), ds.getPort(), ds.getDatabaseName());
        }
        return String.format(
                "jdbc:mysql://%s:%d/%s?useUnicode=true&characterEncoding=utf8&serverTimezone=Asia/Shanghai&useSSL=false&allowPublicKeyRetrieval=true",
                ds.getHost(), ds.getPort(), ds.getDatabaseName());
    }

    private String resolveDriver(String dbType) {
        if (dbType == null) {
            return "com.mysql.cj.jdbc.Driver";
        }
        return switch (dbType.toLowerCase()) {
            case "postgresql", "postgres" -> "org.postgresql.Driver";
            default -> "com.mysql.cj.jdbc.Driver";
        };
    }

    private void closeQuietly(AutoCloseable closeable) {
        if (closeable != null) {
            try {
                closeable.close();
            } catch (Exception e) {
                log.debug("关闭资源异常: {}", e.getMessage());
            }
        }
    }
}
