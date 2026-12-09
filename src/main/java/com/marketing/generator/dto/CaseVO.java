package com.marketing.generator.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@Schema(description = "案例视图")
public class CaseVO {

    @Schema(description = "主键ID", example = "1")
    private Long id;

    @Schema(description = "所属平台", example = "小红书")
    private String platform;

    @Schema(description = "案例标题", example = "夏季防晒霜种草")
    private String title;

    @Schema(description = "案例内容", example = "这款防晒霜 SPF50+ PA++++...")
    private String content;

    @Schema(description = "品牌", example = "耐克")
    private String brand;

    @Schema(description = "标签(逗号分隔)", example = "防晒,夏日")
    private String tags;

    @Schema(description = "配图URL")
    private String imageUrl;

    @Schema(description = "是否展示: 1是 0否", example = "1")
    private Integer enabled;

    @Schema(description = "创建时间", example = "2025-06-23T10:00:00")
    private LocalDateTime createTime;
}
