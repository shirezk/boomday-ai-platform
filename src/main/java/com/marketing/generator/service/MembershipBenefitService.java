package com.marketing.generator.service;

import com.marketing.generator.entity.MembershipBenefit;

import java.math.BigDecimal;
import java.util.List;

public interface MembershipBenefitService {
    /** 获取指定等级的权益配置 */
    MembershipBenefit getByLevel(Integer level);

    /** 获取全部等级权益配置 */
    List<MembershipBenefit> getAll();

    /** 保存/更新指定等级权益 */
    void saveOrUpdate(MembershipBenefit benefit);

    /** 获取用户等级的折扣系数（未配置返回 1.0） */
    BigDecimal getDiscount(Long userId);

    /** 获取指定等级可用模型 ID 列表 */
    List<Long> getModelIds(Integer level);

    /** 获取指定等级功能权限码列表 */
    List<String> getPermissionCodes(Integer level);

    /** 判断用户是否有指定权限码（仅检查会员等级权限，不包含手动授权） */
    boolean hasPermission(Long userId, String code);

    /** 功能码转换为会员权益中的权限码，用于目录与报价展示所需权限 */
    String toPermissionCode(String featureCode);

    /**
     * 校验权益配置中的权限码是否合法，返回不存在的权限码列表。
     * 合法来源包括：用户端权限表、已有权益配置与功能权限映射表。
     */
    List<String> findUnknownPermissionCodes(List<String> codes);

    /**
     * 校验用户是否拥有指定功能权限码（合并查询 sys_user_permission 手动授权 + membership_benefit 等级权益）。
     * 与 {@link #hasPermission} 不同，本方法通过 UNION 查询同时覆盖手动授权与会员等级权益。
     */
    boolean checkFeaturePermission(Long userId, String code);

    /**
     * 检查功能是否可用：功能全局启用 AND 用户有权限
     * @param userId 用户ID
     * @param featureCode 功能编码
     * @return true=可用, false=不可用
     */
    boolean isFeatureAvailable(Long userId, String featureCode);

    /**
     * 检查功能是否可用，如果不可用则抛出 BusinessException
     * @param userId 用户ID
     * @param featureCode 功能编码
     * @throws com.marketing.generator.common.BusinessException 功能不可用时抛出
     */
    void requireFeature(Long userId, String featureCode);
}
