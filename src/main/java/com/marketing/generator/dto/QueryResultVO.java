package com.marketing.generator.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.util.List;
import java.util.Map;

@Data
@Schema(description = "查询执行结果")
public class QueryResultVO {

    @Schema(description = "列名列表")
    private List<String> columns;

    @Schema(description = "行数据")
    private List<Map<String, Object>> rows;

    @Schema(description = "结果行数")
    private Integer rowCount;

    @Schema(description = "执行耗时(毫秒)")
    private Long durationMs;

    @Schema(description = "查询记录ID(手写SQL执行后生成，可用于保存为报表)")
    private Long queryId;

    public QueryResultVO() {
    }

    public QueryResultVO(List<String> columns, List<Map<String, Object>> rows, Long durationMs) {
        this.columns = columns;
        this.rows = rows;
        this.rowCount = rows == null ? 0 : rows.size();
        this.durationMs = durationMs;
    }
}
