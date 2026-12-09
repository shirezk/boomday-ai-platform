package com.marketing.generator.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.util.List;

@Data
@Schema(description = "积分用量统计")
public class UsageStatsVO {

    @Schema(description = "本月消耗积分")
    private Integer monthConsumed;

    @Schema(description = "累计消耗积分")
    private Integer totalConsumed;

    @Schema(description = "按模块统计的消耗列表(用于饼图)")
    private List<ModuleStat> moduleStats;

    @Data
    @Schema(description = "模块消耗统计项")
    public static class ModuleStat {
        @Schema(description = "模块标识")
        private String module;
        @Schema(description = "模块名称")
        private String name;
        @Schema(description = "消耗积分")
        private Integer value;
        @Schema(description = "二级细分项(对占比过大的分类按 ref_llm_model 进一步拆分)")
        private List<SubStat> subItems;
    }

    @Data
    @Schema(description = "二级细分统计项")
    public static class SubStat {
        @Schema(description = "细分维度标识(模型编码/子模块)")
        private String key;
        @Schema(description = "细分维度名称")
        private String name;
        @Schema(description = "消耗积分")
        private Integer value;
    }
}
