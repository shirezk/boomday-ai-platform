package com.marketing.generator.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.util.List;
import java.util.Map;

@Data
@Schema(description = "自然语言查询结果")
public class NaturalLanguageQueryResultVO {

    @Schema(description = "生成的SQL语句")
    private String sql;

    @Schema(description = "列名列表")
    private List<String> columns;

    @Schema(description = "行数据")
    private List<Map<String, Object>> rows;

    @Schema(description = "结果行数")
    private Integer rowCount;

    @Schema(description = "建议图表类型: table/bar/line/pie")
    private String chartType;

    @Schema(description = "执行耗时(毫秒)")
    private Long durationMs;

    @Schema(description = "查询记录ID(若已保存)")
    private Long queryId;
}
