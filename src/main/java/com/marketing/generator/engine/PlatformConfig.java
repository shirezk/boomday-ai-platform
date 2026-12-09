package com.marketing.generator.engine;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.annotation.PostConstruct;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 平台配置中心。借鉴 AiToEarn platformConfigs, 在 @PostConstruct 阶段初始化 14 个主流平台的发布限制,
 * 供 GenerationPlanner / GenerationEngine 等组件查询与校验。
 *
 * <p>平台列表: rednote / douyin / wechat_video / kuaishou / bilibili / wechat_mp /
 * tiktok / youtube / facebook / instagram / threads / twitter / pinterest / linkedin</p>
 */
@Slf4j
@Component
@Schema(description = "平台配置中心")
public class PlatformConfig {

    private static final String CONTENT_TYPE_TEXT = "text";
    private static final String CONTENT_TYPE_IMAGE = "image";
    private static final String CONTENT_TYPE_VIDEO = "video";
    private static final String CONTENT_TYPE_MIXED = "mixed";

    private final Map<String, PlatformConfigItem> configs = new LinkedHashMap<>();

    @PostConstruct
    public void init() {
        register(rednote());
        register(douyin());
        register(wechatVideo());
        register(kuaishou());
        register(bilibili());
        register(wechatMp());
        register(tiktok());
        register(youtube());
        register(facebook());
        register(instagram());
        register(threads());
        register(twitter());
        register(pinterest());
        register(linkedin());
        log.info("PlatformConfig initialized with {} platforms", configs.size());
    }

    private void register(PlatformConfigItem item) {
        configs.put(item.getPlatformCode(), item);
    }

    /**
     * 获取平台配置。不存在返回 null。
     */
    public PlatformConfigItem getConfig(String platformCode) {
        if (platformCode == null) {
            return null;
        }
        return configs.get(platformCode);
    }

    /**
     * 返回所有平台配置(按注册顺序)。
     */
    public List<PlatformConfigItem> listAllPlatforms() {
        return new ArrayList<>(configs.values());
    }

    /**
     * 校验待发布内容是否符合平台限制。返回 ValidationResult:
     * <ul>
     *   <li>passed=true 表示通过</li>
     *   <li>passed=false 时 reason 描述具体越界项</li>
     * </ul>
     */
    public ValidationResult validateContent(String platformCode, String title, String body, List<String> tags) {
        PlatformConfigItem cfg = getConfig(platformCode);
        if (cfg == null) {
            return ValidationResult.fail("不支持的平台: " + platformCode);
        }
        if (title != null) {
            int titleLen = title.length();
            if (titleLen > cfg.getMaxTitleLength()) {
                return ValidationResult.fail("标题超长: " + titleLen + " > " + cfg.getMaxTitleLength()
                        + " (" + cfg.getName() + ")");
            }
        }
        if (body != null && cfg.getMaxBodyLength() > 0) {
            int bodyLen = body.length();
            if (bodyLen > cfg.getMaxBodyLength()) {
                return ValidationResult.fail("正文超长: " + bodyLen + " > " + cfg.getMaxBodyLength()
                        + " (" + cfg.getName() + ")");
            }
        }
        if (tags != null) {
            int tagCount = tags.size();
            if (tagCount > cfg.getTagsMax()) {
                return ValidationResult.fail("标签数量超限: " + tagCount + " > " + cfg.getTagsMax()
                        + " (" + cfg.getName() + ")");
            }
        }
        return ValidationResult.pass(null);
    }

    // ====== 各平台配置(参照 AiToEarn 真实限制) ======

    private PlatformConfigItem rednote() {
        PlatformConfigItem c = new PlatformConfigItem();
        c.setPlatformCode("rednote");
        c.setName("小红书");
        c.setIcon("rednote");
        c.setMaxTitleLength(20);
        c.setMaxBodyLength(1000);
        c.setImageRatio("3:4");
        c.setVideoMaxDuration(null);
        c.setTagsMax(10);
        c.setSupportedContentTypes(Arrays.asList(CONTENT_TYPE_TEXT, CONTENT_TYPE_IMAGE, CONTENT_TYPE_VIDEO, CONTENT_TYPE_MIXED));
        return c;
    }

    private PlatformConfigItem douyin() {
        PlatformConfigItem c = new PlatformConfigItem();
        c.setPlatformCode("douyin");
        c.setName("抖音");
        c.setIcon("douyin");
        c.setMaxTitleLength(55);
        c.setMaxBodyLength(500);
        c.setImageRatio(null);
        c.setVideoMaxDuration(600);
        c.setTagsMax(8);
        c.setSupportedContentTypes(Arrays.asList(CONTENT_TYPE_TEXT, CONTENT_TYPE_VIDEO, CONTENT_TYPE_MIXED));
        return c;
    }

    private PlatformConfigItem wechatVideo() {
        PlatformConfigItem c = new PlatformConfigItem();
        c.setPlatformCode("wechat_video");
        c.setName("视频号");
        c.setIcon("wechat_video");
        c.setMaxTitleLength(30);
        c.setMaxBodyLength(1000);
        c.setImageRatio(null);
        c.setVideoMaxDuration(600);
        c.setTagsMax(3);
        c.setSupportedContentTypes(Arrays.asList(CONTENT_TYPE_TEXT, CONTENT_TYPE_VIDEO, CONTENT_TYPE_MIXED));
        return c;
    }

    private PlatformConfigItem kuaishou() {
        PlatformConfigItem c = new PlatformConfigItem();
        c.setPlatformCode("kuaishou");
        c.setName("快手");
        c.setIcon("kuaishou");
        c.setMaxTitleLength(30);
        c.setMaxBodyLength(2000);
        c.setImageRatio(null);
        c.setVideoMaxDuration(600);
        c.setTagsMax(10);
        c.setSupportedContentTypes(Arrays.asList(CONTENT_TYPE_TEXT, CONTENT_TYPE_VIDEO, CONTENT_TYPE_MIXED));
        return c;
    }

    private PlatformConfigItem bilibili() {
        PlatformConfigItem c = new PlatformConfigItem();
        c.setPlatformCode("bilibili");
        c.setName("B站");
        c.setIcon("bilibili");
        c.setMaxTitleLength(80);
        c.setMaxBodyLength(2000);
        c.setImageRatio("16:9");
        c.setVideoMaxDuration(600);
        c.setTagsMax(10);
        c.setSupportedContentTypes(Arrays.asList(CONTENT_TYPE_TEXT, CONTENT_TYPE_VIDEO, CONTENT_TYPE_MIXED));
        return c;
    }

    private PlatformConfigItem wechatMp() {
        PlatformConfigItem c = new PlatformConfigItem();
        c.setPlatformCode("wechat_mp");
        c.setName("公众号");
        c.setIcon("wechat_mp");
        c.setMaxTitleLength(64);
        c.setMaxBodyLength(20000);
        c.setImageRatio(null);
        c.setVideoMaxDuration(null);
        c.setTagsMax(8);
        c.setSupportedContentTypes(Arrays.asList(CONTENT_TYPE_TEXT, CONTENT_TYPE_MIXED));
        return c;
    }

    private PlatformConfigItem tiktok() {
        PlatformConfigItem c = new PlatformConfigItem();
        c.setPlatformCode("tiktok");
        c.setName("TikTok");
        c.setIcon("tiktok");
        c.setMaxTitleLength(150);
        c.setMaxBodyLength(0);
        c.setImageRatio("9:16");
        c.setVideoMaxDuration(600);
        c.setTagsMax(0);
        c.setSupportedContentTypes(Arrays.asList(CONTENT_TYPE_TEXT, CONTENT_TYPE_VIDEO, CONTENT_TYPE_MIXED));
        return c;
    }

    private PlatformConfigItem youtube() {
        PlatformConfigItem c = new PlatformConfigItem();
        c.setPlatformCode("youtube");
        c.setName("YouTube");
        c.setIcon("youtube");
        c.setMaxTitleLength(100);
        c.setMaxBodyLength(5000);
        c.setImageRatio("16:9");
        c.setVideoMaxDuration(600);
        c.setTagsMax(500);
        c.setSupportedContentTypes(Arrays.asList(CONTENT_TYPE_TEXT, CONTENT_TYPE_VIDEO, CONTENT_TYPE_MIXED));
        return c;
    }

    private PlatformConfigItem facebook() {
        PlatformConfigItem c = new PlatformConfigItem();
        c.setPlatformCode("facebook");
        c.setName("Facebook");
        c.setIcon("facebook");
        c.setMaxTitleLength(80);
        c.setMaxBodyLength(5000);
        c.setImageRatio("1.91:1");
        c.setVideoMaxDuration(240);
        c.setTagsMax(0);
        c.setSupportedContentTypes(Arrays.asList(CONTENT_TYPE_TEXT, CONTENT_TYPE_IMAGE, CONTENT_TYPE_VIDEO, CONTENT_TYPE_MIXED));
        return c;
    }

    private PlatformConfigItem instagram() {
        PlatformConfigItem c = new PlatformConfigItem();
        c.setPlatformCode("instagram");
        c.setName("Instagram");
        c.setIcon("instagram");
        c.setMaxTitleLength(2200);
        c.setMaxBodyLength(2200);
        c.setImageRatio("1:1");
        c.setVideoMaxDuration(90);
        c.setTagsMax(30);
        c.setSupportedContentTypes(Arrays.asList(CONTENT_TYPE_IMAGE, CONTENT_TYPE_VIDEO, CONTENT_TYPE_MIXED));
        return c;
    }

    private PlatformConfigItem threads() {
        PlatformConfigItem c = new PlatformConfigItem();
        c.setPlatformCode("threads");
        c.setName("Threads");
        c.setIcon("threads");
        c.setMaxTitleLength(30);
        c.setMaxBodyLength(500);
        c.setImageRatio(null);
        c.setVideoMaxDuration(null);
        c.setTagsMax(0);
        c.setSupportedContentTypes(Arrays.asList(CONTENT_TYPE_TEXT, CONTENT_TYPE_IMAGE, CONTENT_TYPE_MIXED));
        return c;
    }

    private PlatformConfigItem twitter() {
        PlatformConfigItem c = new PlatformConfigItem();
        c.setPlatformCode("twitter");
        c.setName("X");
        c.setIcon("twitter");
        c.setMaxTitleLength(280);
        c.setMaxBodyLength(280);
        c.setImageRatio("16:9");
        c.setVideoMaxDuration(140);
        c.setTagsMax(0);
        c.setSupportedContentTypes(Arrays.asList(CONTENT_TYPE_TEXT, CONTENT_TYPE_IMAGE, CONTENT_TYPE_VIDEO, CONTENT_TYPE_MIXED));
        return c;
    }

    private PlatformConfigItem pinterest() {
        PlatformConfigItem c = new PlatformConfigItem();
        c.setPlatformCode("pinterest");
        c.setName("Pinterest");
        c.setIcon("pinterest");
        c.setMaxTitleLength(100);
        c.setMaxBodyLength(500);
        c.setImageRatio("2:3");
        c.setVideoMaxDuration(300);
        c.setTagsMax(20);
        c.setSupportedContentTypes(Arrays.asList(CONTENT_TYPE_IMAGE, CONTENT_TYPE_VIDEO, CONTENT_TYPE_MIXED));
        return c;
    }

    private PlatformConfigItem linkedin() {
        PlatformConfigItem c = new PlatformConfigItem();
        c.setPlatformCode("linkedin");
        c.setName("LinkedIn");
        c.setIcon("linkedin");
        c.setMaxTitleLength(100);
        c.setMaxBodyLength(3000);
        c.setImageRatio("1.91:1");
        c.setVideoMaxDuration(600);
        c.setTagsMax(5);
        c.setSupportedContentTypes(Arrays.asList(CONTENT_TYPE_TEXT, CONTENT_TYPE_IMAGE, CONTENT_TYPE_VIDEO, CONTENT_TYPE_MIXED));
        return c;
    }
}
