package com.marketing.generator.service;

import java.util.List;
import java.util.Map;

/**
 * 会员等级-权限映射服务。
 * <p>
 * 维护 membership_permission 表，存储每个会员等级对应的功能权限码列表。
 * 升级会员时自动授予对应权限，降级时自动回收高等级专属权限。
 */
public interface MembershipPermissionService {

    /** 获取指定等级的权限码列表 */
    List<String> getPermissionCodesByLevel(Integer level);

    /** 获取所有等级的权限映射 */
    Map<Integer, List<String>> getAllMappings();

    /** 批量保存指定等级的权限（先删后插） */
    void saveBatch(Integer level, List<String> codes);

    /** 删除指定等级的所有权限映射 */
    void deleteByLevel(Integer level);
}
