package com.marketing.generator.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class DbDesignResultVO {

    private String content;
    private List<Table> tables;
    private String erDiagramCode;
    private String optimizationSuggestions;
    private String securityIssues;

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class Table {
        private String name;
        private String comment;
        private List<Column> columns;
        private String primaryKey;
        private List<String> indexes;
        private List<String> foreignKeys;
        /** 可直接执行的建表 DDL（按目标数据库方言） */
        private String ddl;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class Column {
        private String name;
        private String type;
        private String comment;
        private boolean nullable;
        private String defaultValue;
        private boolean autoIncrement;
    }
}
