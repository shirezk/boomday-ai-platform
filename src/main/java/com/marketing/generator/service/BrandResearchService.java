package com.marketing.generator.service;

import com.marketing.generator.dto.BrandSearchSource;
import com.marketing.generator.dto.GenerateRequest;
import com.marketing.generator.integration.BrandSearchClient;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;

/**
 * 品牌联网调研：生成前检索品牌公开信息，整理为可注入提示词的上下文并附带来源。
 * <p>
 * 搜索开关关闭、关键词为空、纯媒体平台或搜索失败时均静默降级，不阻断文案生成；
 * 同一关键词的搜索结果做短时缓存，避免「一稿多平台」重复调用搜索接口。
 */
@Service
public class BrandResearchService {

    private static final Logger log = LoggerFactory.getLogger(BrandResearchService.class);

    private static final long CACHE_TTL_MS = TimeUnit.MINUTES.toMillis(30);
    private static final long EMPTY_CACHE_TTL_MS = TimeUnit.MINUTES.toMillis(5);
    private static final int CACHE_MAX_SIZE = 500;
    private static final int MAX_CONTEXT_CHARS = 1500;
    private static final int MAX_SNIPPET_CHARS = 200;
    private static final int MAX_SNIPPET_CHARS_TOTAL = 1100;
    private static final int MAX_SOURCES = 5;
    private static final String QUERY_SUFFIX = " 品牌 产品 口碑 最新动态";
    private static final Set<String> MEDIA_ONLY_PLATFORMS = Set.of("AI图片生成", "AI视频生成");
    private static final String GENERIC_BRAND = "通用";

    private final BrandSearchClient brandSearchClient;
    private final BrandService brandService;
    private final ConcurrentHashMap<String, CacheEntry> cache = new ConcurrentHashMap<>();

    public BrandResearchService(BrandSearchClient brandSearchClient, BrandService brandService) {
        this.brandSearchClient = brandSearchClient;
        this.brandService = brandService;
    }

    /**
     * 按请求开关执行品牌调研，并把「品牌档案 + 联网搜索结果」合并写入 req.brandContext。
     * 已存在的品牌档案不会被覆盖，只在后面追加联网信息。
     * 搜索关键词优先取 searchQuery（可用于品牌或品类检索），未传时回退到品牌名。
     */
    public Research enrich(GenerateRequest req, Long userId) {
        if (req == null || Boolean.FALSE.equals(req.getEnableBrandSearch())) {
            return Research.EMPTY;
        }
        String keyword = StringUtils.hasText(req.getSearchQuery()) ? req.getSearchQuery() : req.getBrand();
        if (!StringUtils.hasText(keyword)
                || (!StringUtils.hasText(req.getSearchQuery()) && GENERIC_BRAND.equals(keyword.trim()))) {
            return Research.EMPTY;
        }
        if (MEDIA_ONLY_PLATFORMS.contains(req.getPlatform())) {
            return Research.EMPTY;
        }
        Research research = research(keyword);
        if (!research.used()) {
            return research;
        }
        String existing = req.getBrandContext();
        if (!StringUtils.hasText(existing) && req.getBrandId() != null) {
            existing = brandService.brandContext(req.getBrandId(), userId);
        }
        String merged = StringUtils.hasText(existing)
                ? existing.trim() + "\n\n" + research.contextText()
                : research.contextText();
        req.setBrandContext(merged);
        return research;
    }

    /**
     * 搜索公开信息（按关键词做短时缓存）。
     */
    public Research research(String keyword) {
        if (!StringUtils.hasText(keyword)) {
            return Research.EMPTY;
        }
        String normalized = keyword.trim().toLowerCase(Locale.ROOT);
        long now = System.currentTimeMillis();
        CacheEntry cached = cache.get(normalized);
        if (cached != null && cached.expireAt > now) {
            return cached.research;
        }
        if (cached != null) {
            cache.remove(normalized, cached);
        }
        Research research;
        try {
            List<BrandSearchClient.SearchHit> hits = brandSearchClient.search(keyword.trim() + QUERY_SUFFIX);
            research = buildResearch(hits);
        } catch (Exception e) {
            log.warn("品牌联网搜索失败 keyword={}: {}", keyword, e.getMessage());
            research = Research.EMPTY;
        }
        if (cache.size() >= CACHE_MAX_SIZE) {
            cache.clear();
        }
        long ttl = research.used() ? CACHE_TTL_MS : EMPTY_CACHE_TTL_MS;
        cache.put(normalized, new CacheEntry(research, now + ttl));
        return research;
    }

    private Research buildResearch(List<BrandSearchClient.SearchHit> hits) {
        if (hits == null || hits.isEmpty()) {
            return Research.EMPTY;
        }
        List<BrandSearchSource> sources = new ArrayList<>();
        StringBuilder snippets = new StringBuilder();
        for (BrandSearchClient.SearchHit hit : hits) {
            if (sources.size() >= MAX_SOURCES) {
                break;
            }
            sources.add(BrandSearchSource.builder()
                    .title(hit.title())
                    .url(hit.url())
                    .site(hit.site())
                    .date(hit.date())
                    .build());
            String snippet = normalizeSnippet(hit.snippet());
            if (StringUtils.hasText(snippet) && snippets.length() < MAX_SNIPPET_CHARS_TOTAL) {
                int remain = MAX_SNIPPET_CHARS_TOTAL - snippets.length();
                if (snippet.length() > remain) {
                    snippet = snippet.substring(0, remain);
                }
                snippets.append("- ").append(snippet).append('\n');
            }
        }
        if (sources.isEmpty()) {
            return Research.EMPTY;
        }
        StringBuilder ctx = new StringBuilder("【品牌联网信息（来自公开网络检索，仅作创作参考）】\n");
        if (snippets.length() > 0) {
            ctx.append(snippets);
        } else {
            for (BrandSearchSource source : sources) {
                ctx.append("- ").append(source.getTitle() == null ? "" : source.getTitle()).append('\n');
            }
        }
        ctx.append("参考来源：\n");
        int index = 1;
        for (BrandSearchSource source : sources) {
            String line = index + ". " + (source.getTitle() == null ? "来源" : source.getTitle())
                    + " - " + (source.getUrl() == null ? "" : source.getUrl()) + "\n";
            if (ctx.length() + line.length() > MAX_CONTEXT_CHARS) {
                break;
            }
            ctx.append(line);
            index++;
        }
        String text = ctx.length() > MAX_CONTEXT_CHARS
                ? ctx.substring(0, MAX_CONTEXT_CHARS)
                : ctx.toString();
        return new Research(true, text, List.copyOf(sources));
    }

    private String normalizeSnippet(String snippet) {
        if (!StringUtils.hasText(snippet)) {
            return "";
        }
        String value = snippet.replaceAll("\\s+", " ").trim();
        if (value.length() > MAX_SNIPPET_CHARS) {
            value = value.substring(0, MAX_SNIPPET_CHARS);
        }
        return value;
    }

    /**
     * 联网调研结果；used=false 表示未搜索或搜索失败，contextText 为空串。
     */
    public record Research(boolean used, String contextText, List<BrandSearchSource> sources) {

        public static final Research EMPTY = new Research(false, "", List.of());
    }

    private static final class CacheEntry {
        private final Research research;
        private final long expireAt;

        private CacheEntry(Research research, long expireAt) {
            this.research = research;
            this.expireAt = expireAt;
        }
    }
}
