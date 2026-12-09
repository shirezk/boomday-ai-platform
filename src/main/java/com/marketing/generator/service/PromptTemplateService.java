package com.marketing.generator.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.marketing.generator.engine.PromptPolicy;
import com.marketing.generator.engine.PromptTemplates;
import com.marketing.generator.entity.SysPlatformChannel;
import com.marketing.generator.entity.SysPrompt;
import com.marketing.generator.mapper.SysPlatformChannelMapper;
import com.marketing.generator.mapper.SysPromptMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

@Component
public class PromptTemplateService {

    private static final Logger log = LoggerFactory.getLogger(PromptTemplateService.class);
    private static final long CACHE_TTL_MS = 60_000L;

    private final SysPromptMapper sysPromptMapper;
    private final SysPlatformChannelMapper sysPlatformChannelMapper;
    private final PromptExperimentService promptExperimentService;
    private final Map<String, String> defaults = new ConcurrentHashMap<>();
    private final Map<String, CacheEntry> cache = new ConcurrentHashMap<>();

    private static final Map<String, String> PLATFORM_FALLBACK_MAP = Map.ofEntries(
            Map.entry("小红书", "xhs_fallback"),
            Map.entry("抖音", "douyin_fallback"),
            Map.entry("B站", "bili_fallback"),
            Map.entry("公众号", "wechat_fallback"),
            Map.entry("微信公众号", "wechat_fallback"),
            Map.entry("微博", "weibo_fallback"),
            Map.entry("知乎", "zhihu_fallback"),
            Map.entry("视频脚本", "video_script_fallback"),
            Map.entry("热点洞察", "hot_analysis_fallback"),
            Map.entry("AI图片生成", "ai_image_fallback"),
            Map.entry("AI视频生成", "ai_video_fallback")
    );

    private static final Map<String, String> PLATFORM_SKILL_MAP = Map.ofEntries(
            Map.entry("小红书", "xhs_skill"),
            Map.entry("抖音", "douyin_skill"),
            Map.entry("B站", "bili_skill"),
            Map.entry("公众号", "wechat_skill"),
            Map.entry("微信公众号", "wechat_skill"),
            Map.entry("微博", "weibo_skill"),
            Map.entry("知乎", "zhihu_skill"),
            Map.entry("视频脚本", "video_script_skill"),
            Map.entry("热点洞察", "hot_analysis_skill"),
            Map.entry("AI图片生成", "ai_image_skill"),
            Map.entry("AI视频生成", "ai_video_skill")
    );

    public PromptTemplateService(SysPromptMapper sysPromptMapper,
                                 SysPlatformChannelMapper sysPlatformChannelMapper,
                                 PromptExperimentService promptExperimentService) {
        this.sysPromptMapper = sysPromptMapper;
        this.sysPlatformChannelMapper = sysPlatformChannelMapper;
        this.promptExperimentService = promptExperimentService;
        defaults.put("xhs_fallback", PromptTemplates.XHS_FALLBACK);
        defaults.put("xhs_skill", PromptTemplates.XHS_SKILL);
        defaults.put("xhs_image_skill", PromptTemplates.XHS_IMAGE_SKILL);
        defaults.put("douyin_fallback", PromptTemplates.DOUYIN_FALLBACK);
        defaults.put("douyin_skill", PromptTemplates.DOUYIN_SKILL);
        defaults.put("bili_fallback", PromptTemplates.BILI_FALLBACK);
        defaults.put("bili_skill", PromptTemplates.BILI_SKILL);
        defaults.put("wechat_fallback", PromptTemplates.WECHAT_FALLBACK);
        defaults.put("wechat_skill", PromptTemplates.WECHAT_SKILL);
        defaults.put("weibo_fallback", PromptTemplates.WEIBO_FALLBACK);
        defaults.put("weibo_skill", PromptTemplates.WEIBO_SKILL);
        defaults.put("zhihu_fallback", PromptTemplates.ZHIHU_FALLBACK);
        defaults.put("zhihu_skill", PromptTemplates.ZHIHU_SKILL);
        defaults.put("video_script_fallback", PromptTemplates.VIDEO_SCRIPT_FALLBACK);
        defaults.put("video_script_skill", PromptTemplates.VIDEO_SCRIPT_SKILL);
        defaults.put("hot_analysis_fallback", PromptTemplates.HOT_ANALYSIS_FALLBACK);
        defaults.put("hot_analysis_skill", PromptTemplates.HOT_ANALYSIS_SKILL);
        defaults.put("ai_image_fallback", PromptTemplates.AI_IMAGE_FALLBACK);
        defaults.put("ai_image_skill", PromptTemplates.AI_IMAGE_SKILL);
        defaults.put("ai_video_fallback", PromptTemplates.AI_VIDEO_FALLBACK);
        defaults.put("ai_video_skill", PromptTemplates.AI_VIDEO_SKILL);
        log.info("提示词公共契约版本={}，平台提示词来源：数据库优先，缺失时回退代码常量",
                PromptPolicy.CONTRACT_VERSION);
    }

    public String getPrompt(String code) {
        if (code == null) {
            return "";
        }
        CacheEntry entry = cache.get(code);
        if (entry != null && System.currentTimeMillis() < entry.expireAt) {
            return entry.content;
        }
        try {
            // 仅 published 状态的提示词参与运行时拼装，草稿/下线配置不会直接影响线上
            SysPrompt prompt = sysPromptMapper.selectOne(new LambdaQueryWrapper<SysPrompt>()
                    .eq(SysPrompt::getCode, code)
                    .eq(SysPrompt::getPromptStatus, "published")
                    .eq(SysPrompt::getEnabled, 1)
                    .last("LIMIT 1"));
            if (prompt != null && prompt.getContent() != null && !prompt.getContent().isBlank()) {
                String content = prompt.getContent();
                cache.put(code, new CacheEntry(content, System.currentTimeMillis() + CACHE_TTL_MS));
                log.debug("提示词来源=database code={}", code);
                return content;
            }
        } catch (Exception e) {
            log.warn("读取提示词配置失败, code={}, 使用默认值", code, e);
        }
        String def = defaults.getOrDefault(code, "");
        cache.put(code, new CacheEntry(def, System.currentTimeMillis() + CACHE_TTL_MS));
        log.debug("提示词来源=code_fallback code={}", code);
        return def;
    }

    /**
     * 读取提示词并应用 A/B 实验（有 userId 时才参与实验并记录曝光）。
     */
    public String getPrompt(String code, Long userId, Long genTaskId) {
        String base = getPrompt(code);
        if (userId == null || promptExperimentService == null) {
            return base;
        }
        return promptExperimentService.apply(code, base, userId, genTaskId);
    }

    public String getFallbackByPlatform(String platform) {
        if (platform == null || platform.isBlank()) {
            return "";
        }
        String code = PLATFORM_FALLBACK_MAP.get(platform);
        if (code == null) {
            return "";
        }
        return getPrompt(code);
    }

    public String getSkillByPlatform(String platform) {
        if (platform == null || platform.isBlank()) {
            return "";
        }
        String code = PLATFORM_SKILL_MAP.get(platform);
        if (code == null) {
            return "";
        }
        return getPrompt(code);
    }

    public String getFallbackByPlatform(String platform, Long userId, Long genTaskId) {
        String code = codeOfFallback(platform);
        if (code.isEmpty()) {
            return "";
        }
        return userId == null ? getPrompt(code) : getPrompt(code, userId, genTaskId);
    }

    public String getSkillByPlatform(String platform, Long userId, Long genTaskId) {
        String code = codeOfSkill(platform);
        if (code.isEmpty()) {
            return "";
        }
        return userId == null ? getPrompt(code) : getPrompt(code, userId, genTaskId);
    }

    public String getFallbackByPlatformAndChannel(String platform, String channel) {
        return getFallbackByPlatformAndChannel(platform, channel, null, null);
    }

    public String getFallbackByPlatformAndChannel(String platform, String channel,
                                                  Long userId, Long genTaskId) {
        if (channel == null || channel.isBlank()) {
            return userId == null ? getFallbackByPlatform(platform)
                    : getPrompt(codeOfFallback(platform), userId, genTaskId);
        }
        String code = channel + "_fallback";
        String result = getPrompt(code, userId, genTaskId);
        if (result == null || result.isBlank()) {
            return userId == null ? getFallbackByPlatform(platform)
                    : getPrompt(codeOfFallback(platform), userId, genTaskId);
        }
        return result;
    }

    public String getSkillByPlatformAndChannel(String platform, String channel) {
        return getSkillByPlatformAndChannel(platform, channel, null, null);
    }

    public String getSkillByPlatformAndChannel(String platform, String channel,
                                               Long userId, Long genTaskId) {
        if (channel == null || channel.isBlank()) {
            return userId == null ? getSkillByPlatform(platform)
                    : getPrompt(codeOfSkill(platform), userId, genTaskId);
        }
        String code = channel + "_skill";
        String result = getPrompt(code, userId, genTaskId);
        if (result == null || result.isBlank()) {
            return userId == null ? getSkillByPlatform(platform)
                    : getPrompt(codeOfSkill(platform), userId, genTaskId);
        }
        return result;
    }

    private String codeOfFallback(String platform) {
        return platform == null ? "" : PLATFORM_FALLBACK_MAP.getOrDefault(platform, "");
    }

    private String codeOfSkill(String platform) {
        return platform == null ? "" : PLATFORM_SKILL_MAP.getOrDefault(platform, "");
    }

    public List<SysPlatformChannel> listChannelsByPlatform(String platform) {
        if (platform == null || platform.isBlank()) {
            return Collections.emptyList();
        }
        return sysPlatformChannelMapper.selectList(new LambdaQueryWrapper<SysPlatformChannel>()
                .eq(SysPlatformChannel::getPlatform, platform)
                .eq(SysPlatformChannel::getEnabled, 1)
                .orderByAsc(SysPlatformChannel::getSortOrder));
    }

    public String getImageSkill() {
        return getPrompt("xhs_image_skill");
    }

    public void evict(String code) {
        if (code != null) {
            cache.remove(code);
        }
    }

    public void evictAll() {
        cache.clear();
    }

    private static class CacheEntry {
        final String content;
        final long expireAt;

        CacheEntry(String content, long expireAt) {
            this.content = content;
            this.expireAt = expireAt;
        }
    }
}
