package com.marketing.generator.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

@Data
@Schema(description = "积分流水分页查询")
public class PointsLogPageQuery {

    @Schema(description = "页码", example = "1")
    private Long current = 1L;

    @Schema(description = "每页条数", example = "10")
    private Long size = 10L;

    @Schema(description = "用户ID(可选)", example = "1")
    private Long userId;

    @Schema(description = "类型(可选,取值: recharge/consume)", example = "recharge")
    private String type;

    @Schema(description = "消耗模块(可选,如: marketing/chatbot/data/audit/voice)", example = "marketing")
    private String module;

    @Schema(description = "起始时间(可选,yyyy-MM-dd)", example = "2026-07-01")
    private String startDate;

    @Schema(description = "结束时间(可选,yyyy-MM-dd)", example = "2026-07-31")
    private String endDate;
}
