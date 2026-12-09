package com.marketing.generator.dto;

import lombok.Data;

/**
 * 广告素材生成 Agent 请求
 * 输入一个产品广告 brief，由 Agent 自动编排完成从需求理解到素材产出的全流程。
 */
@Data
public class AdAgentRequest {

    private String productName;

    private String category;

    private String sellingPoints;

    private String targetAudience;

    private String price;

    private String platform;

    private String marketingGoal;

    private String budget;

    private Integer duration;

    private String extraRequirement;
}
