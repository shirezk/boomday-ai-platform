package com.marketing.generator.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.util.Map;

@Data
@Schema(description = "积分消耗预估结果")
public class PointsEstimateVO {

    @Schema(description = "总消耗积分", example = "20")
    private Integer totalCost;

    @Schema(description = "分项明细: key=分项名, value=积分数")
    private Map<String, Integer> detail;

    @Schema(description = "余额是否足够", example = "true")
    private Boolean sufficient;

    public static PointsEstimateVO of(Integer totalCost, Map<String, Integer> detail, Boolean sufficient) {
        PointsEstimateVO vo = new PointsEstimateVO();
        vo.setTotalCost(totalCost);
        vo.setDetail(detail);
        vo.setSufficient(sufficient);
        return vo;
    }
}
