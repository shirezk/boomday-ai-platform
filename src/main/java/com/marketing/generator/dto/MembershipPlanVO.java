package com.marketing.generator.dto;

import cn.hutool.json.JSONUtil;
import com.marketing.generator.entity.Membership;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.util.Collections;
import java.util.List;

@Data
@Schema(description = "会员套餐视图")
public class MembershipPlanVO {

    @Schema(description = "主键ID")
    private Long id;

    @Schema(description = "会员等级: 1=免费 2=专业 3=企业")
    private Integer level;

    @Schema(description = "等级名称")
    private String name;

    @Schema(description = "等级描述")
    private String description;

    @Schema(description = "月度积分额度")
    private Integer monthlyCredits;

    @Schema(description = "功能权益列表")
    private List<String> features;

    @Schema(description = "积分消耗折扣")
    private Double discount;

    @Schema(description = "月费(元)")
    private Double priceMonthly;

    @Schema(description = "年费(元)")
    private Double priceYearly;

    @Schema(description = "是否当前等级")
    private Boolean current;

    public static MembershipPlanVO from(Membership m) {
        MembershipPlanVO vo = new MembershipPlanVO();
        vo.setId(m.getId());
        vo.setLevel(m.getLevel());
        vo.setName(m.getName());
        vo.setDescription(m.getDescription());
        vo.setMonthlyCredits(m.getMonthlyCredits());
        vo.setDiscount(m.getDiscount());
        vo.setPriceMonthly(m.getPriceMonthly());
        vo.setPriceYearly(m.getPriceYearly());
        vo.setFeatures(parseFeatures(m.getFeatures()));
        vo.setCurrent(false);
        return vo;
    }

    private static List<String> parseFeatures(String features) {
        if (features == null || features.isBlank()) {
            return Collections.emptyList();
        }
        try {
            return JSONUtil.parseArray(features).toList(String.class);
        } catch (Exception e) {
            return Collections.emptyList();
        }
    }
}
