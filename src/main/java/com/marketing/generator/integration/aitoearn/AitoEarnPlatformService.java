package com.marketing.generator.integration.aitoearn;

import cn.hutool.json.JSONArray;
import cn.hutool.json.JSONObject;
import cn.hutool.json.JSONUtil;
import com.marketing.generator.common.BusinessException;
import com.marketing.generator.dto.aitoearn.PlatformVO;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * AiToEarn 开放平台元数据服务
 * <p>
 * 提供平台列表查询与账号列表查询能力。
 * 平台元数据接口无需 userId，使用系统级 API Key。
 */
@Service
public class AitoEarnPlatformService {

    private static final String PATH_PLATFORMS = "/channels/platforms";
    private static final String PATH_ACCOUNTS = "/channels/accounts";

    private final AitoEarnClient client;

    public AitoEarnPlatformService(AitoEarnClient client) {
        this.client = client;
    }

    /**
     * 列出所有支持的平台元数据
     * <p>
     * 调用 GET /channels/platforms，使用系统级 API Key（userId=null）。
     * authorized 字段统一设为 false，由本地数据库判断授权状态。
     *
     * @return 平台列表（id/name/icon/authorized/status）
     */
    public List<PlatformVO> listPlatforms() {
        String resp = client.get(PATH_PLATFORMS, null, null);
        String data = client.parseData(resp);
        Object parsed = JSONUtil.parse(data);
        JSONArray arr;
        if (parsed instanceof JSONArray) {
            arr = (JSONArray) parsed;
        } else if (parsed instanceof JSONObject) {
            JSONObject obj = (JSONObject) parsed;
            arr = obj.getJSONArray("list");
            if (arr == null) {
                arr = obj.getJSONArray("platforms");
            }
            if (arr == null) {
                arr = obj.getJSONArray("data");
            }
            if (arr == null) {
                throw new BusinessException(500, "AiToEarn 平台列表解析失败: " + data);
            }
        } else {
            return Collections.emptyList();
        }
        return parseArray(arr);
    }

    private List<PlatformVO> parseArray(JSONArray arr) {
        List<PlatformVO> list = new ArrayList<>(arr.size());
        for (int i = 0; i < arr.size(); i++) {
            JSONObject o = arr.getJSONObject(i);
            PlatformVO vo = new PlatformVO();
            vo.setId(getStr(o, "platform", "id", "code"));
            vo.setName(resolveDisplayName(o));
            vo.setIcon(getStr(o, "logoUrl", "icon", "avatar", "logo"));
            vo.setAuthorized(false);
            vo.setStatus(getStr(o, "status", "authStatus"));
            list.add(vo);
        }
        return list;
    }

    /**
     * 解析平台显示名称
     * <p>
     * displayName 可能是 {zh-CN: "抖音", en: "Douyin"} 结构或字符串，
     * 优先取 zh-CN，其次 en，最后回退到 platform 字段。
     */
    private String resolveDisplayName(JSONObject o) {
        Object displayName = o.get("displayName");
        if (displayName instanceof JSONObject) {
            JSONObject dn = (JSONObject) displayName;
            String name = dn.getStr("zh-CN");
            if (name != null && !name.isEmpty()) {
                return name;
            }
            name = dn.getStr("en");
            if (name != null && !name.isEmpty()) {
                return name;
            }
        } else if (displayName instanceof String) {
            String name = (String) displayName;
            if (!name.isEmpty()) {
                return name;
            }
        }
        return getStr(o, "platform", "id", "code");
    }

    /**
     * 查询账号列表
     * <p>
     * 调用 GET /channels/accounts?types=douyin&types=xiaohongshu，
     * 返回原始 JSON 字符串（含 {code, message, data}），由调用方解析。
     *
     * @param types  平台类型列表（如 ["douyin", "xiaohongshu"]）
     * @param userId 用户 ID
     * @return 原始 JSON 字符串
     */
    public String listAccounts(List<String> types, Long userId) {
        Map<String, String> params = new LinkedHashMap<>();
        if (types != null && !types.isEmpty()) {
            params.put("types", String.join(",", types));
        }
        return client.get(PATH_ACCOUNTS, params, userId);
    }

    private String getStr(JSONObject o, String... keys) {
        for (String k : keys) {
            String v = o.getStr(k);
            if (v != null) {
                return v;
            }
        }
        return null;
    }
}
