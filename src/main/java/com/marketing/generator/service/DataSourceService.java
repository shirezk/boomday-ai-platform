package com.marketing.generator.service;

import com.marketing.generator.dto.ColumnMetaVO;
import com.marketing.generator.dto.QueryResultVO;
import com.marketing.generator.entity.DataSource;

import java.util.List;

public interface DataSourceService {

    DataSource createDataSource(DataSource dataSource);

    DataSource getDataSource(Long id, Long userId);

    DataSource getDataSourceOwned(Long id, Long userId);

    List<DataSource> listDataSources(Long userId);

    DataSource updateDataSource(DataSource dataSource);

    void deleteDataSource(Long id, Long userId);

    boolean testConnection(Long id, Long userId);

    List<String> getTables(Long id, Long userId);

    List<ColumnMetaVO> getTableColumns(Long id, Long userId, String tableName);

    QueryResultVO executeQuery(Long id, Long userId, String sql);
}
