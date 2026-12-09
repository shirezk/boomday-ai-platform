package com.marketing.generator.service;

import cn.hutool.json.JSONArray;
import cn.hutool.json.JSONObject;
import cn.hutool.json.JSONUtil;
import com.marketing.generator.dto.HotTopicVO;
import com.marketing.generator.integration.HotTopicClient;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 平台实时热点：优先拉取第三方实时热榜，按平台缓存 5 分钟；
 * 拉取失败时回退到最近一次成功结果，再回退到平台推荐话题，保证页面始终可用。
 */
@Slf4j
@Service
public class HotTopicService {

    private static final long CACHE_TTL_MS = 5 * 60 * 1000L;
    private static final int MAX_ITEMS = 12;
    private static final String DEFAULT_PLATFORM = "微博";

    private static final Map<String, String> PLATFORM_KEYS = Map.of(
            "小红书", "rednote",
            "抖音", "douyin",
            "B站", "bili",
            "微博", "weibo",
            "公众号", "weibo",
            "微信公众号", "weibo",
            "知乎", "zhihu"
    );

    private static final Map<String, List<String>> FALLBACK_TOPICS = Map.of(
            "小红书", List.of("秋冬穿搭", "暖冬好物", "圣诞礼物", "跨年旅行", "家居氛围感", "护肤维稳", "通勤穿搭", "周末去哪儿"),
            "抖音", List.of("黑五好物", "冬日美食", "滑雪旅行", "跨年倒计时", "国货测评", "萌宠日常", "城市夜游", "开箱测评"),
            "B站", List.of("年度盘点", "数码新品评测", "期末复习", "跨年晚会", "AI工具实测", "游戏新版本", "知识区上新", "国创动画"),
            "微博", List.of("双11返场", "黑五海淘", "年终总结", "跨年旅行", "冬季健康", "AI新工具", "黄金价格", "寒潮降温"),
            "公众号", List.of("年终复盘", "行业趋势", "双11数据", "冬季健康", "品牌营销案例", "跨年文案", "年度关键词", "消费观察"),
            "微信公众号", List.of("年终复盘", "行业趋势", "双11数据", "冬季健康", "品牌营销案例", "跨年文案", "年度关键词", "消费观察"),
            "知乎", List.of("年终总结怎么写", "冬季保暖", "AI行业趋势", "考研冲刺", "职场复盘", "理财规划", "副业选择", "租房避坑")
    );

    private final HotTopicClient hotTopicClient;
    private final Map<String, CacheEntry> cache = new ConcurrentHashMap<>();
    private final Map<String, Long> lastFetchAt = new ConcurrentHashMap<>();

    public HotTopicService(HotTopicClient hotTopicClient) {
        this.hotTopicClient = hotTopicClient;
    }

    public HotTopicVO getTopics(String platform, boolean forceRefresh) {
        String name = normalizePlatform(platform);
        String key = PLATFORM_KEYS.getOrDefault(name, "weibo");
        long now = System.currentTimeMillis();

        CacheEntry cached = cache.get(key);
        if (!forceRefresh && cached != null && cached.expireAt > now) {
            return build(name, cached.items, true, cached.updatedAt, null);
        }
        // 强制刷新做 15 秒节流，避免用户连续点击把上游打到限流
        Long lastFetch = lastFetchAt.get(key);
        if (forceRefresh && cached != null && lastFetch != null && now - lastFetch < 15_000L) {
            return build(name, cached.items, true, cached.updatedAt, "热点刚刚刷新过，请稍后再试");
        }

        try {
            String raw = hotTopicClient.fetchHotQuick(key);
            List<String> items = parseTitles(raw);
            if (!items.isEmpty()) {
                cache.put(key, new CacheEntry(items, now + CACHE_TTL_MS, now));
                lastFetchAt.put(key, now);
                return build(name, items, true, now, null);
            }
        } catch (Exception e) {
            log.warn("拉取{}实时热点失败: {}", name, e.getMessage());
        }

        if (cached != null && !cached.items.isEmpty()) {
            return build(name, cached.items, false, cached.updatedAt, "实时热点暂时不可用，展示最近一次获取结果");
        }
        return build(name, FALLBACK_TOPICS.getOrDefault(name, FALLBACK_TOPICS.get(DEFAULT_PLATFORM)),
                false, now, "实时热点暂时不可用，展示推荐话题");
    }

    private String normalizePlatform(String platform) {
        if (platform == null || platform.isBlank()) {
            return DEFAULT_PLATFORM;
        }
        return PLATFORM_KEYS.containsKey(platform) ? platform : DEFAULT_PLATFORM;
    }

    private HotTopicVO build(String platform, List<String> items, boolean realtime, long updatedAt, String message) {
        HotTopicVO vo = new HotTopicVO();
        vo.setPlatform(platform);
        vo.setItems(items);
        vo.setRealtime(realtime);
        vo.setUpdatedAt(updatedAt);
        vo.setMessage(message);
        return vo;
    }

    private List<String> parseTitles(String raw) {
        if (raw == null || raw.isBlank()) {
            return List.of();
        }
        try {
            JSONObject root = JSONUtil.parseObj(raw);
            JSONArray data = root.getJSONArray("data");
            if (data == null || data.isEmpty()) {
                return List.of();
            }
            List<String> items = new ArrayList<>();
            Set<String> seen = new LinkedHashSet<>();
            for (int i = 0; i < data.size() && items.size() < MAX_ITEMS; i++) {
                JSONObject item = data.getJSONObject(i);
                if (item == null) {
                    continue;
                }
                String title = item.getStr("title");
                if (title == null || title.isBlank()) {
                    title = item.getStr("name");
                }
                if (title == null || title.isBlank()) {
                    continue;
                }
                title = title.trim();
                if (title.length() > 60) {
                    title = title.substring(0, 60);
                }
                if (seen.add(title)) {
                    items.add(title);
                }
            }
            return items;
        } catch (Exception e) {
            log.warn("解析热点数据失败: {}", e.getMessage());
            return List.of();
        }
    }

    private record CacheEntry(List<String> items, long expireAt, long updatedAt) {
    }
}
