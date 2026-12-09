package com.marketing.generator.service;

import com.marketing.generator.dto.aitoearn.AuthorizeUrlVO;
import com.marketing.generator.dto.aitoearn.PlatformWithAuthVO;
import com.marketing.generator.entity.AitoEarnPlatformAccount;

import java.util.List;

/**
 * 平台账号管理服务
 * <p>
 * 管理用户已授权的第三方平台账号，包括授权 URL 获取、授权状态轮询与删除。
 * AiToEarn 采用「获取 URL + sessionId → 前端轮询状态」模式，自动管理 token，无需刷新。
 */
public interface PlatformAccountService {

    /**
     * 查询用户已授权账号列表
     *
     * @param userId 用户ID
     * @return 已授权账号列表
     */
    List<AitoEarnPlatformAccount> listAccounts(Long userId);

    /**
     * 返回 14 个平台元数据 + 当前用户授权状态
     *
     * @param userId 用户ID
     * @return 平台元数据列表
     */
    List<PlatformWithAuthVO> listPlatformsWithAuth(Long userId);

    /**
     * 获取授权 URL（含 sessionId）
     *
     * @param platform 平台代码
     * @param userId   用户ID
     * @return 授权 URL 响应（url / sessionId / expiresAt）
     */
    AuthorizeUrlVO getAuthorizeUrl(String platform, Long userId);

    /**
     * 查询授权状态，完成时保存账号信息
     *
     * @param platform  平台代码
     * @param sessionId 授权会话ID
     * @param userId    用户ID
     * @return 保存后的账号信息；pending 时返回 null
     */
    AitoEarnPlatformAccount checkAuthStatus(String platform, String sessionId, Long userId);

    /**
     * 删除账号（校验权限）
     *
     * @param accountId 账号ID
     * @param userId    用户ID
     */
    void deleteAccount(Long accountId, Long userId);
}
