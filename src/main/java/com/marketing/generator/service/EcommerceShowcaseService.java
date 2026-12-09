package com.marketing.generator.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.marketing.generator.common.BusinessException;
import com.marketing.generator.engine.XiaohongshuImageFlow;
import com.marketing.generator.entity.EcommerceShowcaseAsset;
import com.marketing.generator.entity.SysLlmModel;
import com.marketing.generator.mapper.EcommerceShowcaseAssetMapper;
import com.marketing.generator.mapper.SysLlmModelMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Service;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executor;

/**
 * 电商功能示例图服务：
 * - 读取已生成的示例图资源；
 * - 资源缺失时使用平台已配置的图片模型异步生成并缓存；
 * - 同一场景做并发与冷却保护，避免重复消耗图片额度。
 */
@Service
public class EcommerceShowcaseService {

    private static final Logger log = LoggerFactory.getLogger(EcommerceShowcaseService.class);

    private static final long COOLDOWN_MS = 3 * 60 * 1000L;

    private final EcommerceShowcaseAssetMapper assetMapper;
    private final SysLlmModelMapper sysLlmModelMapper;
    private final ImageDispatchService imageDispatchService;
    private final VideoStorageService videoStorageService;
    private final Executor taskExecutor;

    private final Set<String> inFlight = ConcurrentHashMap.newKeySet();
    private final Map<String, Long> lastTriggerAt = new ConcurrentHashMap<>();

    public EcommerceShowcaseService(EcommerceShowcaseAssetMapper assetMapper,
                                    SysLlmModelMapper sysLlmModelMapper,
                                    ImageDispatchService imageDispatchService,
                                    VideoStorageService videoStorageService,
                                    @Qualifier("videoTaskExecutor") Executor taskExecutor) {
        this.assetMapper = assetMapper;
        this.sysLlmModelMapper = sysLlmModelMapper;
        this.imageDispatchService = imageDispatchService;
        this.videoStorageService = videoStorageService;
        this.taskExecutor = taskExecutor;
    }

    public Map<String, Object> getShowcase(String scene) {
        List<EcommerceShowcaseCatalog.AssetPrompt> prompts = EcommerceShowcaseCatalog.get(scene);
        if (prompts == null || prompts.isEmpty()) {
            throw new BusinessException(400, "未知的示例展示场景");
        }

        List<EcommerceShowcaseAsset> assets = assetMapper.selectList(
                new LambdaQueryWrapper<EcommerceShowcaseAsset>()
                        .eq(EcommerceShowcaseAsset::getSceneCode, scene));
        Map<String, EcommerceShowcaseAsset> assetMap = new LinkedHashMap<>();
        for (EcommerceShowcaseAsset asset : assets) {
            assetMap.put(asset.getAssetKey(), asset);
        }

        Map<String, String> urls = new LinkedHashMap<>();
        Map<String, String> errors = new LinkedHashMap<>();
        int ready = 0;
        boolean failed = false;
        for (EcommerceShowcaseCatalog.AssetPrompt prompt : prompts) {
            EcommerceShowcaseAsset asset = assetMap.get(prompt.key());
            if (asset != null && "READY".equals(asset.getStatus())
                    && asset.getImageUrl() != null && !asset.getImageUrl().isBlank()) {
                urls.put(prompt.key(), asset.getImageUrl());
                ready++;
            } else if (asset != null && "FAILED".equals(asset.getStatus())) {
                failed = true;
                errors.put(prompt.key(), asset.getErrorMsg());
            }
        }

        boolean generating = inFlight.contains(scene);
        if (!generating && ready < prompts.size()) {
            generating = maybeTrigger(scene, ready, prompts.size());
        }

        String status;
        if (ready >= prompts.size()) {
            status = "READY";
        } else if (generating) {
            status = "GENERATING";
        } else if (ready > 0) {
            status = "PARTIAL";
        } else if (failed) {
            status = "FAILED";
        } else {
            status = "PENDING";
        }

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("scene", scene);
        result.put("status", status);
        result.put("generating", generating);
        result.put("ready", ready);
        result.put("total", prompts.size());
        result.put("assets", urls);
        result.put("errors", errors);
        return result;
    }

    /**
     * 强制重试：清除失败状态与冷却时间，立即重新生成。
     */
    public Map<String, Object> retry(String scene) {
        List<EcommerceShowcaseCatalog.AssetPrompt> prompts = EcommerceShowcaseCatalog.get(scene);
        if (prompts == null || prompts.isEmpty()) {
            throw new BusinessException(400, "未知的示例展示场景");
        }
        List<EcommerceShowcaseAsset> assets = assetMapper.selectList(
                new LambdaQueryWrapper<EcommerceShowcaseAsset>()
                        .eq(EcommerceShowcaseAsset::getSceneCode, scene));
        for (EcommerceShowcaseAsset asset : assets) {
            if (!"READY".equals(asset.getStatus())) {
                asset.setStatus("PENDING");
                asset.setErrorMsg(null);
                assetMapper.updateById(asset);
            }
        }
        lastTriggerAt.remove(scene);
        boolean generating = inFlight.contains(scene);
        if (!generating) {
            generating = maybeTrigger(scene, 0, prompts.size());
        }
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("scene", scene);
        result.put("generating", generating);
        return result;
    }

    private boolean maybeTrigger(String scene, int ready, int total) {
        if (ready >= total) {
            return false;
        }
        Long last = lastTriggerAt.get(scene);
        long now = System.currentTimeMillis();
        if (last != null && now - last < COOLDOWN_MS) {
            return inFlight.contains(scene);
        }
        if (!inFlight.add(scene)) {
            return true;
        }
        lastTriggerAt.put(scene, now);
        taskExecutor.execute(() -> {
            try {
                generateScene(scene);
            } catch (Exception e) {
                log.error("电商示例图生成异常, scene={}", scene, e);
            } finally {
                inFlight.remove(scene);
            }
        });
        return true;
    }

    private void generateScene(String scene) {
        List<EcommerceShowcaseCatalog.AssetPrompt> prompts = EcommerceShowcaseCatalog.get(scene);
        if (prompts == null) {
            return;
        }
        List<String> modelCodes = pickImageModelCodes();
        if (modelCodes.isEmpty()) {
            log.warn("未配置可用的图片生成模型, 跳过示例图生成, scene={}", scene);
            for (EcommerceShowcaseCatalog.AssetPrompt prompt : prompts) {
                upsertAsset(scene, prompt.key(), "FAILED", null,
                        "未配置可用的图片生成模型", null);
            }
            return;
        }

        log.info("开始生成电商示例图, scene={}, models={}, 数量={}", scene, modelCodes, prompts.size());
        for (EcommerceShowcaseCatalog.AssetPrompt prompt : prompts) {
            EcommerceShowcaseAsset existing = findAsset(scene, prompt.key());
            if (existing != null && "READY".equals(existing.getStatus())
                    && existing.getImageUrl() != null && !existing.getImageUrl().isBlank()) {
                continue;
            }
            upsertAsset(scene, prompt.key(), "GENERATING", null, null, modelCodes.get(0));

            boolean success = false;
            String lastError = null;
            for (String modelCode : modelCodes) {
                try {
                    String response = imageDispatchService.generateImage(
                            modelCode, prompt.prompt(), prompt.aspectRatio());
                    List<String> urls = XiaohongshuImageFlow.extractImageUrls(response);
                    if (urls.isEmpty()) {
                        lastError = "图片模型 " + modelCode + " 未返回图片数据";
                        continue;
                    }
                    String finalUrl = persistRemoteImage(urls.get(0));
                    upsertAsset(scene, prompt.key(), "READY", finalUrl, null, modelCode);
                    success = true;
                    break;
                } catch (Exception e) {
                    lastError = "图片模型 " + modelCode + " 生成失败: " + e.getMessage();
                    log.warn("电商示例图生成失败, scene={}, key={}, model={}, error={}",
                            scene, prompt.key(), modelCode, e.getMessage());
                }
            }
            if (!success) {
                upsertAsset(scene, prompt.key(), "FAILED", null, truncate(lastError),
                        modelCodes.get(0));
            }
        }
        log.info("电商示例图生成完成, scene={}", scene);
    }

    private List<String> pickImageModelCodes() {
        List<SysLlmModel> models = sysLlmModelMapper.selectList(
                new LambdaQueryWrapper<SysLlmModel>()
                        .eq(SysLlmModel::getModelType, "image")
                        .eq(SysLlmModel::getEnabled, 1)
                        .orderByAsc(SysLlmModel::getSortOrder));
        if (models == null || models.isEmpty()) {
            return List.of();
        }
        List<String> supported = new java.util.ArrayList<>();
        List<String> others = new java.util.ArrayList<>();
        for (SysLlmModel model : models) {
            String provider = model.getProvider();
            if ("minimax_image".equals(provider) || "zhipu_video".equals(provider)) {
                supported.add(model.getCode());
            } else {
                others.add(model.getCode());
            }
        }
        supported.addAll(others);
        return supported;
    }

    /**
     * 将第三方返回的临时图片 URL 转存到本地 /files，避免链接过期或跨域导致图片无法显示。
     */
    private String persistRemoteImage(String url) {
        if (url == null || url.isBlank() || url.startsWith("/files") || url.startsWith("data:")) {
            return url;
        }
        if (!url.startsWith("http")) {
            return url;
        }
        try {
            String localUrl = videoStorageService.downloadImage(System.currentTimeMillis(), url);
            if (localUrl != null && !localUrl.isBlank()) {
                return localUrl;
            }
        } catch (Exception e) {
            log.warn("电商示例图转存本地失败, 保留原URL: {}", e.getMessage());
        }
        return url;
    }

    private EcommerceShowcaseAsset findAsset(String scene, String assetKey) {
        return assetMapper.selectOne(new LambdaQueryWrapper<EcommerceShowcaseAsset>()
                .eq(EcommerceShowcaseAsset::getSceneCode, scene)
                .eq(EcommerceShowcaseAsset::getAssetKey, assetKey)
                .last("LIMIT 1"));
    }

    private void upsertAsset(String scene, String assetKey, String status, String imageUrl,
                              String errorMsg, String modelCode) {
        EcommerceShowcaseAsset existing = findAsset(scene, assetKey);
        if (existing == null) {
            EcommerceShowcaseAsset asset = new EcommerceShowcaseAsset();
            asset.setSceneCode(scene);
            asset.setAssetKey(assetKey);
            asset.setStatus(status);
            asset.setImageUrl(imageUrl);
            asset.setErrorMsg(errorMsg);
            asset.setModelCode(modelCode);
            assetMapper.insert(asset);
            return;
        }
        existing.setStatus(status);
        existing.setImageUrl(imageUrl);
        existing.setErrorMsg(errorMsg);
        existing.setModelCode(modelCode);
        assetMapper.updateById(existing);
    }

    private String truncate(String message) {
        if (message == null) {
            return "未知错误";
        }
        return message.length() > 480 ? message.substring(0, 480) : message;
    }
}
