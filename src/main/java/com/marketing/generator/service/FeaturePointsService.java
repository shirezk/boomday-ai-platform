package com.marketing.generator.service;

import com.marketing.generator.entity.FeaturePoints;

import java.util.List;

public interface FeaturePointsService {

    int getCost(String featureCode);

    /** 判断指定功能编码是否启用（功能开关检查） */
    boolean isFeatureEnabled(String featureCode);

    List<FeaturePoints> listEnabled();
}
