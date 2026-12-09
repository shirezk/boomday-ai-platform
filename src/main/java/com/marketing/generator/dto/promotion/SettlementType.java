package com.marketing.generator.dto.promotion;

/**
 * 推广任务结算类型常量
 *  - CPS: 按销售分成(Cost Per Sale)
 *  - CPE: 按互动量(Cost Per Engagement)
 *  - CPM: 按曝光量(Cost Per Mille)
 */
public final class SettlementType {

    public static final String CPS = "CPS";
    public static final String CPE = "CPE";
    public static final String CPM = "CPM";

    private SettlementType() {
    }

    public static boolean isValid(String type) {
        return CPS.equals(type) || CPE.equals(type) || CPM.equals(type);
    }
}
