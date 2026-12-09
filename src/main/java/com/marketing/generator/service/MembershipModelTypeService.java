package com.marketing.generator.service;

import java.util.List;

/**
 * 会员等级-模型类型映射服务。
 * <p>
 * 维护 membership_model_type 表，存储每个会员等级可用的模型类型列表。
 * 用于在查询可用模型 / 校验模型访问权限时，按会员等级过滤不支持的模型类型。
 */
public interface MembershipModelTypeService {

    /** 获取指定等级支持的模型类型列表 */
    List<String> getModelTypesByLevel(Integer level);

    /** 判断指定等级是否支持某模型类型 */
    boolean isModelTypeAllowed(Integer level, String modelType);
}
