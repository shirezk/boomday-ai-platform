package com.marketing.generator.service.impl;

import cn.hutool.json.JSONArray;
import cn.hutool.json.JSONObject;
import cn.hutool.json.JSONUtil;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.marketing.generator.common.AesUtil;
import com.marketing.generator.common.BusinessException;
import com.marketing.generator.dto.aitoearn.AuthStatusVO;
import com.marketing.generator.dto.aitoearn.AuthorizeUrlVO;
import com.marketing.generator.dto.aitoearn.PlatformAccountVO;
import com.marketing.generator.dto.aitoearn.PlatformWithAuthVO;
import com.marketing.generator.entity.AitoEarnPlatformAccount;
import com.marketing.generator.integration.aitoearn.AitoEarnAuthService;
import com.marketing.generator.integration.aitoearn.AitoEarnPlatformService;
import com.marketing.generator.mapper.AitoEarnPlatformAccountMapper;
import com.marketing.generator.service.PlatformAccountService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * 平台账号管理服务实现
 * <p>
 * 依赖 AiToEarn 授权/平台服务，采用「URL + sessionId 轮询」授权模式。
 * AiToEarn 自动管理 token，无需本地刷新。
 */
@Service
public class PlatformAccountServiceImpl implements PlatformAccountService {

    private static final Logger log = LoggerFactory.getLogger(PlatformAccountServiceImpl.class);

    /** 14 个平台元数据：platformCode -> { name, icon(emoji) } */
    private static final List<PlatformMeta> PLATFORM_METAS = Arrays.asList(
            new PlatformMeta("douyin", "抖音", "🎵"),
            new PlatformMeta("rednote", "小红书", "📕"),
            new PlatformMeta("wechat_video", "视频号", "📹"),
            new PlatformMeta("kuaishou", "快手", "⚡"),
            new PlatformMeta("bilibili", "B站", "📺"),
            new PlatformMeta("wechat_mp", "公众号", "💬"),
            new PlatformMeta("tiktok", "TikTok", "🎶"),
            new PlatformMeta("youtube", "YouTube", "▶️"),
            new PlatformMeta("facebook", "Facebook", "👍"),
            new PlatformMeta("instagram", "Instagram", "📷"),
            new PlatformMeta("threads", "Threads", "🧵"),
            new PlatformMeta("twitter", "X", "✖️"),
            new PlatformMeta("pinterest", "Pinterest", "📌"),
            new PlatformMeta("linkedin", "LinkedIn", "💼")
    );

    private final AitoEarnPlatformAccountMapper accountMapper;
    private final AitoEarnAuthService authService;
    private final AitoEarnPlatformService platformService;
    private final AesUtil aesUtil;

    public PlatformAccountServiceImpl(AitoEarnPlatformAccountMapper accountMapper,
                                     AitoEarnAuthService authService,
                                     AitoEarnPlatformService platformService,
                                     AesUtil aesUtil) {
        this.accountMapper = accountMapper;
        this.authService = authService;
        this.platformService = platformService;
        this.aesUtil = aesUtil;
    }

    @Override
    public List<AitoEarnPlatformAccount> listAccounts(Long userId) {
        if (userId == null) {
            throw new BusinessException(401, "用户未登录");
        }
        LambdaQueryWrapper<AitoEarnPlatformAccount> wrapper = new LambdaQueryWrapper<>();
        wrapper.eq(AitoEarnPlatformAccount::getUserId, userId)
                .orderByDesc(AitoEarnPlatformAccount::getCreatedAt);
        return accountMapper.selectList(wrapper);
    }

    @Override
    public AuthorizeUrlVO getAuthorizeUrl(String platform, Long userId) {
        if (userId == null) {
            throw new BusinessException(401, "用户未登录");
        }
        validatePlatform(platform);
        return authService.getAuthorizeUrl(platform, userId);
    }

    @Override
    public AitoEarnPlatformAccount checkAuthStatus(String platform, String sessionId, Long userId) {
        if (userId == null) {
            throw new BusinessException(401, "用户未登录");
        }
        validatePlatform(platform);
        AuthStatusVO statusVO = authService.checkAuthStatus(platform, sessionId, userId);
        String status = statusVO.getStatus();
        if ("pending".equalsIgnoreCase(status)) {
            return null;
        }
        if ("failed".equalsIgnoreCase(status)) {
            throw new BusinessException(500, "授权失败");
        }
        if (!"completed".equalsIgnoreCase(status)) {
            return null;
        }
        // 授权完成，获取账号详情并入库
        String aitoearnAccountId = statusVO.getAccountId();
        String accountName = null;
        String avatar = null;
        try {
            String accountsJson = platformService.listAccounts(List.of(platform), userId);
            accountName = extractAccountField(accountsJson, aitoearnAccountId, "nickname");
            avatar = extractAccountField(accountsJson, aitoearnAccountId, "avatar");
        } catch (Exception e) {
            log.warn("获取账号详情失败: platform={}, accountId={}, err={}",
                    platform, aitoearnAccountId, e.getMessage());
        }
        // 同一平台支持多账号：按 user + platform + aitoearnAccountId 幂等 upsert，不再覆盖旧账号
        AitoEarnPlatformAccount existing = null;
        if (StringUtils.hasText(aitoearnAccountId)) {
            LambdaQueryWrapper<AitoEarnPlatformAccount> wrapper = new LambdaQueryWrapper<>();
            wrapper.eq(AitoEarnPlatformAccount::getUserId, userId)
                    .eq(AitoEarnPlatformAccount::getPlatform, platform)
                    .eq(AitoEarnPlatformAccount::getAitoearnAccountId, aitoearnAccountId)
                    .last("LIMIT 1");
            existing = accountMapper.selectOne(wrapper);
        }

        AitoEarnPlatformAccount account = existing != null ? existing : new AitoEarnPlatformAccount();
        account.setUserId(userId);
        account.setPlatform(platform);
        account.setAitoearnAccountId(aitoearnAccountId);
        if (accountName != null) {
            account.setAccountName(accountName);
        }
        if (avatar != null) {
            account.setAvatar(avatar);
        }
        account.setStatus("active");

        if (existing != null) {
            accountMapper.updateById(account);
        } else {
            accountMapper.insert(account);
        }
        return account;
    }

    @Override
    public void deleteAccount(Long accountId, Long userId) {
        if (userId == null) {
            throw new BusinessException(401, "用户未登录");
        }
        AitoEarnPlatformAccount account = accountMapper.selectById(accountId);
        if (account == null) {
            throw new BusinessException(404, "账号不存在");
        }
        if (!userId.equals(account.getUserId())) {
            throw new BusinessException(403, "无权操作他人账号");
        }
        accountMapper.deleteById(accountId);
    }

    /**
     * 返回 14 个平台元数据
     */
    public List<PlatformMeta> listPlatformMetas() {
        return PLATFORM_METAS;
    }

    /**
     * 构造 14 个平台元数据 + 当前用户授权状态列表
     */
    @Override
    public List<PlatformWithAuthVO> listPlatformsWithAuth(Long userId) {
        List<AitoEarnPlatformAccount> accounts = listAccounts(userId);
        // 同一平台可能授权多个账号，这里按平台分组返回完整列表
        Map<String, List<AitoEarnPlatformAccount>> accountMap = accounts.stream()
                .collect(Collectors.groupingBy(AitoEarnPlatformAccount::getPlatform,
                        LinkedHashMap::new, Collectors.toList()));
        List<PlatformWithAuthVO> result = new ArrayList<>(PLATFORM_METAS.size());
        for (PlatformMeta meta : PLATFORM_METAS) {
            PlatformWithAuthVO vo = new PlatformWithAuthVO();
            vo.setPlatformCode(meta.platformCode);
            vo.setName(meta.name);
            vo.setIcon(meta.icon);
            List<AitoEarnPlatformAccount> platformAccounts = accountMap.get(meta.platformCode);
            if (platformAccounts != null && !platformAccounts.isEmpty()) {
                vo.setAuthorized(true);
                vo.setStatus(platformAccounts.get(0).getStatus());
                for (AitoEarnPlatformAccount acc : platformAccounts) {
                    vo.getAccounts().add(toAccountVO(acc));
                }
            } else {
                vo.setAuthorized(false);
                vo.setStatus("unauthorized");
            }
            result.add(vo);
        }
        return result;
    }

    private PlatformAccountVO toAccountVO(AitoEarnPlatformAccount acc) {
        PlatformAccountVO vo = new PlatformAccountVO();
        vo.setId(acc.getId());
        vo.setPlatform(acc.getPlatform());
        vo.setAitoearnAccountId(acc.getAitoearnAccountId());
        vo.setAccountName(acc.getAccountName());
        vo.setAvatar(acc.getAvatar());
        vo.setStatus(acc.getStatus());
        vo.setExpiresAt(acc.getExpiresAt());
        vo.setAuthorized("active".equalsIgnoreCase(acc.getStatus())
                || "expired".equalsIgnoreCase(acc.getStatus()));
        return vo;
    }

    private void validatePlatform(String platform) {
        if (platform == null || platform.isEmpty()) {
            throw new BusinessException(400, "platform 不能为空");
        }
        for (PlatformMeta meta : PLATFORM_METAS) {
            if (meta.platformCode.equalsIgnoreCase(platform)) {
                return;
            }
        }
        throw new BusinessException(400, "不支持的平台: " + platform);
    }

    /**
     * 从账号列表 JSON 中提取指定账号的字段值
     * <p>
     * 兼容标准响应 {data:{list:[...]}} 与直接 {list:[...]} 结构。
     */
    private String extractAccountField(String accountsJson, String accountId, String field) {
        if (accountsJson == null || accountsJson.isEmpty() || accountId == null) {
            return null;
        }
        try {
            JSONObject root = JSONUtil.parseObj(accountsJson);
            JSONArray list = root.getJSONArray("list");
            if (list == null) {
                Object dataObj = root.get("data");
                if (dataObj instanceof JSONObject) {
                    list = ((JSONObject) dataObj).getJSONArray("list");
                }
            }
            if (list == null) {
                return null;
            }
            for (int i = 0; i < list.size(); i++) {
                JSONObject acc = list.getJSONObject(i);
                String id = firstNonEmpty(acc.getStr("id"), acc.getStr("accountId"));
                if (accountId.equals(id)) {
                    return acc.getStr(field);
                }
            }
        } catch (Exception e) {
            log.warn("解析账号列表失败: {}", e.getMessage());
        }
        return null;
    }

    private String firstNonEmpty(String... values) {
        if (values == null) {
            return null;
        }
        for (String v : values) {
            if (v != null && !v.isEmpty()) {
                return v;
            }
        }
        return null;
    }

    /** 平台元数据内部载体 */
    public static class PlatformMeta {
        public final String platformCode;
        public final String name;
        public final String icon;

        public PlatformMeta(String platformCode, String name, String icon) {
            this.platformCode = platformCode;
            this.name = name;
            this.icon = icon;
        }
    }
}
