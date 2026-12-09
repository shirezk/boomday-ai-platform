package com.marketing.generator.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("data_queries")
@Schema(description = "数据分析-查询与报表")
public class DataQuery {

    @TableId(type = IdType.AUTO)
    @Schema(description = "主键ID")
    private Long id;

    @Schema(description = "所属用户ID")
    private Long userId;

    @Schema(description = "关联数据源ID")
    private Long dataSourceId;

    @Schema(description = "查询名称")
    private String name;

    @Schema(description = "查询描述")
    private String description;

    @Schema(description = "自然语言问题")
    private String naturalLanguage;

    @Schema(description = "生成的SQL语句")
    private String sqlContent;

    @Schema(description = "图表类型: table/bar/line/pie")
    private String chartType;

    @Schema(description = "是否保存为报表: 0否 1是")
    private Integer isSavedReport;

    @Schema(description = "刷新间隔(分钟)")
    private Integer refreshIntervalMinutes;

    @Schema(description = "AI洞察文本")
    private String aiInsight;

    @Schema(description = "最近执行时间")
    private LocalDateTime lastRunTime;

    @Schema(description = "状态: active/archived")
    private String status;

    @Schema(description = "创建时间")
    private LocalDateTime createTime;

    @Schema(description = "更新时间")
    private LocalDateTime updateTime;
}
