package com.marketing.generator.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.util.ArrayList;
import java.util.List;

/**
 * CSV 导入结果。
 */
@Data
@Schema(description = "内容效果导入结果")
public class ContentMetricImportResultVO {

    @Schema(description = "数据行总数")
    private int total;

    @Schema(description = "成功导入行数")
    private int imported;

    @Schema(description = "失败行数")
    private int failed;

    @Schema(description = "失败原因（最多保留 50 条）")
    private List<String> errors = new ArrayList<>();
}
