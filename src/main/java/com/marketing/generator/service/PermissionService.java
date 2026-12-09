package com.marketing.generator.service;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.marketing.generator.dto.PermissionUpsertDTO;
import com.marketing.generator.dto.PermissionVO;

import java.util.List;

public interface PermissionService {

    List<PermissionVO> listAll();

    List<PermissionVO> listByPlatform(String platform);

    /**
     * 权限点分页查询，支持按平台与编码/名称关键字筛选。
     */
    Page<PermissionVO> page(long current, long size, String platform, String keyword);

    Long create(PermissionUpsertDTO dto);

    void update(Long id, PermissionUpsertDTO dto);

    void delete(Long id);

    List<String> getPermissionCodesByUserId(Long userId);

    void grantPermissions(Long userId, List<String> codes);

    /**
     * 合并授权：将给定权限码追加到用户已有手动授权中，不覆盖已有权限。
     * 已存在的权限码不会重复插入。
     */
    void mergePermissions(Long userId, List<String> codes);

    /**
     * 回收指定权限码：仅从 sys_user_permission 手动授权表中删除给定权限码，
     * 不影响会员等级通过 membership_permission 动态生效的权限。
     */
    void revokePermissions(Long userId, List<String> codes);

    List<PermissionVO> getUserPermissions(Long userId);
}
