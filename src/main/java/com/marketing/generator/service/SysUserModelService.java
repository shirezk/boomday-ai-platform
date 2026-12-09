package com.marketing.generator.service;

import com.marketing.generator.entity.SysLlmModel;

import java.util.List;
import java.util.Map;

/**
 * 用户-大模型手动授权服务。
 *
 * <p>支持在会员等级模型之上叠加用户级别的模型权限覆盖：</p>
 * <ul>
 *   <li>{@link #getUserModelIds} 仅查询手动分配的模型ID</li>
 *   <li>{@link #getUserAvailableModelIds} 合并会员等级模型 ∪ 手动分配模型</li>
 *   <li>{@link #getUserModelDetail} 返回按来源区分的模型详情</li>
 * </ul>
 */
public interface SysUserModelService {

    /** 获取用户手动分配的模型ID列表 */
    List<Long> getUserModelIds(Long userId);

    /** 获取用户可用模型ID（会员等级模型 ∪ 手动分配模型） */
    List<Long> getUserAvailableModelIds(Long userId);

    /** 批量授予模型权限（已存在的跳过） */
    void grantModels(Long userId, List<Long> modelIds);

    /** 撤销单个模型权限 */
    void revokeModel(Long userId, Long modelId);

    /**
     * 返回用户模型详情，区分来源。
     *
     * @return Map 包含两个键：
     *         <ul>
     *           <li>membershipModels: 会员等级模型列表</li>
     *           <li>userModels: 手动分配模型列表</li>
     *         </ul>
     */
    Map<String, List<SysLlmModel>> getUserModelDetail(Long userId);
}
