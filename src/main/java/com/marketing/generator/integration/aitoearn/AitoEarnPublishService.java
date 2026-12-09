package com.marketing.generator.integration.aitoearn;

import cn.hutool.json.JSONArray;
import cn.hutool.json.JSONObject;
import cn.hutool.json.JSONUtil;
import com.marketing.generator.common.BusinessException;
import com.marketing.generator.dto.aitoearn.PublishFlowDTO;
import com.marketing.generator.dto.aitoearn.PublishResultVO;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;

import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * AiToEarn 发布服务
 * <p>
 * 提供发布流创建、执行、状态查询能力，覆盖多平台一键发布。
 */
@Service
public class AitoEarnPublishService {

    private static final String PATH_PUBLISH_FLOW = "/publish/flow";
    private static final String PATH_PUBLISH_EXECUTE = "/publish/execute";
    private static final String PATH_PUBLISH_STATUS = "/publish/status/";

    private final AitoEarnClient client;

    public AitoEarnPublishService(AitoEarnClient client) {
        this.client = client;
    }

    /**
     * 创建发布流
     *
     * @param dto    发布内容（标题/正文/媒体/平台/定时）
     * @param userId 用户 ID
     * @return flowId（发布流 ID）
     */
    public Long createFlow(PublishFlowDTO dto, Long userId) {
        if (dto == null) {
            throw new BusinessException(400, "PublishFlowDTO 不能为空");
        }
        if (dto.getPlatforms() == null || dto.getPlatforms().isEmpty()) {
            throw new BusinessException(400, "至少选择一个目标平台");
        }
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("title", dto.getTitle());
        body.put("body", dto.getBody());
        body.put("mediaUrls", dto.getMediaUrls() == null ? new ArrayList<>() : dto.getMediaUrls());
        body.put("platforms", dto.getPlatforms());
        if (dto.getPlatformAccounts() != null && !dto.getPlatformAccounts().isEmpty()) {
            body.put("platformAccounts", dto.getPlatformAccounts());
        }
        if (dto.getScheduledAt() != null) {
            body.put("scheduledAt", dto.getScheduledAt().format(DateTimeFormatter.ISO_LOCAL_DATE_TIME));
        }
        if (userId != null) {
            body.put("userId", userId);
        }
        String resp = client.post(PATH_PUBLISH_FLOW, body, userId);
        String data = client.parseData(resp);
        JSONObject obj = JSONUtil.parseObj(data);
        Long flowId = obj.getLong("flowId");
        if (flowId == null) {
            flowId = obj.getLong("id");
        }
        if (flowId == null) {
            throw new BusinessException(500, "AiToEarn 创建发布流未返回 flowId: " + data);
        }
        return flowId;
    }

    /**
     * 执行发布流（触发实际发布）
     *
     * @param flowId 发布流 ID
     * @param userId 用户 ID
     * @return 发布结果列表（每平台一条）
     */
    public List<PublishResultVO> executeFlow(Long flowId, Long userId) {
        if (flowId == null) {
            throw new BusinessException(400, "flowId 不能为空");
        }
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("flowId", flowId);
        if (userId != null) {
            body.put("userId", userId);
        }
        String resp = client.post(PATH_PUBLISH_EXECUTE, body, userId);
        String data = client.parseData(resp);
        return parseResults(data);
    }

    /**
     * 查询发布流状态（每平台状态 + postUrl）
     *
     * @param flowId 发布流 ID
     * @param userId 用户 ID
     * @return 发布结果列表
     */
    public List<PublishResultVO> getFlowStatus(Long flowId, Long userId) {
        if (flowId == null) {
            throw new BusinessException(400, "flowId 不能为空");
        }
        String resp = client.get(PATH_PUBLISH_STATUS + flowId, null, userId);
        String data = client.parseData(resp);
        return parseResults(data);
    }

    private List<PublishResultVO> parseResults(String data) {
        Object parsed = JSONUtil.parse(data);
        JSONArray arr;
        if (parsed instanceof JSONArray) {
            arr = (JSONArray) parsed;
        } else if (parsed instanceof JSONObject) {
            JSONObject obj = (JSONObject) parsed;
            arr = obj.getJSONArray("results");
            if (arr == null) {
                arr = obj.getJSONArray("list");
            }
            if (arr == null) {
                arr = obj.getJSONArray("platforms");
            }
            if (arr == null) {
                // 单平台结果，包成单元素数组
                arr = new JSONArray();
                arr.add(obj);
            }
        } else {
            return new ArrayList<>();
        }
        List<PublishResultVO> list = new ArrayList<>(arr.size());
        for (int i = 0; i < arr.size(); i++) {
            JSONObject o = arr.getJSONObject(i);
            PublishResultVO vo = new PublishResultVO();
            vo.setFlowId(o.getLong("flowId") != null ? o.getLong("flowId") : o.getLong("id"));
            vo.setPlatform(firstNonNullOrNull(o, "platform", "platformId", "code"));
            vo.setStatus(firstNonNullOrNull(o, "status", "state"));
            vo.setPostUrl(firstNonNullOrNull(o, "postUrl", "url", "permalink"));
            vo.setError(firstNonNullOrNull(o, "error", "errorMessage", "message"));
            // A2: 防御式提取指标字段（端点若不含指标则保持 null，同步层跳过）
            vo.setImpressions(firstLong(o, "impressions", "views", "viewCount", "playCount", "readCount"));
            vo.setLikes(firstLong(o, "likes", "likeCount", "diggCount"));
            vo.setComments(firstLong(o, "comments", "commentCount"));
            vo.setShares(firstLong(o, "shares", "shareCount"));
            vo.setClicks(firstLong(o, "clicks", "clickCount"));
            vo.setConversions(firstLong(o, "conversions", "conversionCount"));
            vo.setSpend(firstDecimal(o, "spend", "cost"));
            vo.setRevenue(firstDecimal(o, "revenue", "income"));
            vo.setRawJson(o.toString());
            list.add(vo);
        }
        return list;
    }

    private Long firstLong(JSONObject o, String... keys) {
        for (String k : keys) {
            Object v = o.get(k);
            if (v != null) {
                try {
                    return Long.parseLong(v.toString().trim());
                } catch (NumberFormatException ignored) {
                }
            }
        }
        return null;
    }

    private BigDecimal firstDecimal(JSONObject o, String... keys) {
        for (String k : keys) {
            Object v = o.get(k);
            if (v != null) {
                try {
                    return new BigDecimal(v.toString().trim());
                } catch (NumberFormatException ignored) {
                }
            }
        }
        return null;
    }

    private String firstNonNullOrNull(JSONObject o, String... keys) {
        for (String k : keys) {
            String v = o.getStr(k);
            if (v != null) {
                return v;
            }
        }
        return null;
    }
}
