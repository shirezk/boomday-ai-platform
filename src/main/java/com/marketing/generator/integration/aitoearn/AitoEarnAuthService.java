package com.marketing.generator.integration.aitoearn;

import cn.hutool.json.JSONArray;
import cn.hutool.json.JSONObject;
import cn.hutool.json.JSONUtil;
import com.marketing.generator.common.BusinessException;
import com.marketing.generator.dto.aitoearn.AuthStatusVO;
import com.marketing.generator.dto.aitoearn.AuthorizeUrlVO;
import org.springframework.stereotype.Service;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * AiToEarn 开放平台授权服务
 * <p>
 * 采用「获取授权 URL + sessionId → 前端轮询状态」模式，而非 OAuth code 回调模式。
 * AiToEarn 自动管理 token，无需刷新。
 */
@Service
public class AitoEarnAuthService {

    private static final String PATH_AUTH_URL = "/channels/accounts/auth/";
    private static final String PATH_AUTH_STATUS = "/channels/accounts/auth/";

    private final AitoEarnClient client;

    public AitoEarnAuthService(AitoEarnClient client) {
        this.client = client;
    }

    /**
     * 获取第三方平台授权 URL
     * <p>
     * 调用 GET /channels/accounts/auth/{platform}，返回授权 URL 与 sessionId。
     * 前端打开 url 后，通过 sessionId 轮询 {@link #checkAuthStatus} 获取授权结果。
     *
     * @param platform 平台标识（如 douyin / xiaohongshu）
     * @param userId   用户 ID（用于查找用户级 API Key）
     * @return 授权 URL 响应（含 url / sessionId / expiresAt）
     */
    public AuthorizeUrlVO getAuthorizeUrl(String platform, Long userId) {
        if (platform == null || platform.isEmpty()) {
            throw new BusinessException(400, "platform 不能为空");
        }
        Map<String, String> params = new LinkedHashMap<>();
        // callbackUrl 为可选参数，授权完成由前端轮询状态接口检测，无需回调跳转
        String resp = client.get(PATH_AUTH_URL + platform, params, userId);
        String data = client.parseData(resp);
        JSONObject obj = JSONUtil.parseObj(data);
        AuthorizeUrlVO vo = new AuthorizeUrlVO();
        vo.setUrl(obj.getStr("url"));
        vo.setSessionId(obj.getStr("sessionId"));
        vo.setExpiresAt(obj.getStr("expiresAt"));
        if (vo.getUrl() == null || vo.getUrl().isEmpty()) {
            throw new BusinessException(500, "AiToEarn 未返回授权 URL: " + data);
        }
        if (vo.getSessionId() == null || vo.getSessionId().isEmpty()) {
            throw new BusinessException(500, "AiToEarn 未返回授权会话ID: " + data);
        }
        return vo;
    }

    /**
     * 查询授权状态
     * <p>
     * 调用 GET /channels/accounts/auth/{platform}/status/{sessionId}，返回授权状态。
     *
     * @param platform  平台标识
     * @param sessionId 授权会话 ID（由 {@link #getAuthorizeUrl} 返回）
     * @param userId    用户 ID
     * @return 授权状态响应（status: pending/completed/failed）
     */
    public AuthStatusVO checkAuthStatus(String platform, String sessionId, Long userId) {
        if (platform == null || platform.isEmpty()) {
            throw new BusinessException(400, "platform 不能为空");
        }
        if (sessionId == null || sessionId.isEmpty()) {
            throw new BusinessException(400, "sessionId 不能为空");
        }
        String resp = client.get(PATH_AUTH_STATUS + platform + "/status/" + sessionId, null, userId);
        String data = client.parseData(resp);
        JSONObject obj = JSONUtil.parseObj(data);
        AuthStatusVO vo = new AuthStatusVO();
        vo.setSessionId(obj.getStr("sessionId"));
        vo.setStatus(obj.getStr("status"));
        vo.setRequiresSelection(obj.getBool("requiresSelection"));
        vo.setAccountId(obj.getStr("accountId"));
        JSONArray accountIds = obj.getJSONArray("accountIds");
        if (accountIds != null) {
            vo.setAccountIds(accountIds.toList(String.class));
        }
        vo.setErrorCode(obj.getInt("errorCode"));
        return vo;
    }
}
