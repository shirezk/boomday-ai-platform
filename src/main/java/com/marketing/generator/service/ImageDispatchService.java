package com.marketing.generator.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import cn.hutool.json.JSONObject;
import cn.hutool.json.JSONUtil;
import com.marketing.generator.common.BusinessException;
import com.marketing.generator.config.StorageProperties;
import com.marketing.generator.dto.ImageGenParams;
import com.marketing.generator.entity.SysLlmModel;
import com.marketing.generator.integration.MinimaxMediaClient;
import com.marketing.generator.integration.VolcArkImageClient;
import com.marketing.generator.integration.ZhipuImageClient;
import com.marketing.generator.mapper.SysLlmModelMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.Base64;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

@Component
public class ImageDispatchService {

    private static final Logger log = LoggerFactory.getLogger(ImageDispatchService.class);

    private static final long CACHE_TTL_MS = 60_000L;
    private static final DateTimeFormatter DATE_FMT = DateTimeFormatter.ofPattern("yyyyMMdd");

    private final SysLlmModelMapper sysLlmModelMapper;
    private final MinimaxMediaClient minimaxMediaClient;
    private final ZhipuImageClient zhipuImageClient;
    private final VolcArkImageClient volcArkImageClient;
    private final StorageProperties storageProperties;
    private final VideoStorageService videoStorageService;
    private final Map<String, CacheEntry> cache = new ConcurrentHashMap<>();

    public ImageDispatchService(SysLlmModelMapper sysLlmModelMapper,
                                 MinimaxMediaClient minimaxMediaClient,
                                 ZhipuImageClient zhipuImageClient,
                                 VolcArkImageClient volcArkImageClient,
                                 StorageProperties storageProperties,
                                 VideoStorageService videoStorageService) {
        this.sysLlmModelMapper = sysLlmModelMapper;
        this.minimaxMediaClient = minimaxMediaClient;
        this.zhipuImageClient = zhipuImageClient;
        this.volcArkImageClient = volcArkImageClient;
        this.storageProperties = storageProperties;
        this.videoStorageService = videoStorageService;
    }

    public String generateImage(String modelCode, String prompt, String aspectRatio) {
        return generateImage(modelCode, prompt, aspectRatio, null);
    }

    public String generateImage(String modelCode, String prompt, String aspectRatio, String referenceImage) {
        SysLlmModel model = getModelConfig(modelCode);
        String provider = model.getProvider();
        String modelName = model.getModelName();
        ImageGenParams params = ImageGenParams.builder()
                .model(modelName)
                .aspectRatio(aspectRatio)
                .n(1)
                .build();
        switch (provider) {
            case "minimax_image": {
                // MiniMax 无法访问 localhost/私有地址，本地参考图转 base64 内联
                String inlineReference = videoStorageService.toInlineImage(referenceImage);
                if (referenceImage != null && !referenceImage.isBlank() && inlineReference == null) {
                    // 参考图存在但无法内联时必须明确失败，避免静默丢弃导致商品/人物随机生成
                    throw new BusinessException(400, "参考图已不可读取，请重新上传商品图后再生成");
                }
                String resp = minimaxMediaClient.generateImage(prompt, params, inlineReference);
                JSONObject obj = JSONUtil.parseObj(resp);
                JSONObject baseResp = obj.getJSONObject("base_resp");
                if (baseResp != null && baseResp.getInt("status_code", 0) != 0) {
                    String apiMsg = baseResp.getStr("status_msg", "未知错误");
                    if (apiMsg != null && apiMsg.contains("disallowed image url")) {
                        throw new BusinessException(500, "MiniMax图片生成失败: 参考图地址不可公网访问。"
                                + "可将人物一致性设为「无」后重试，或检查服务器上传目录是否可读。(原始: " + apiMsg + ")");
                    }
                    throw new BusinessException(500, "MiniMax图片生成失败: " + apiMsg
                            + " (code=" + baseResp.getInt("status_code") + ")");
                }
                return resp;
            }
            case "zhipu_video": {
                // 智谱通道同时承载图片模型（GLM-Image / CogView-4）
                String resp = zhipuImageClient.generateImage(modelName, prompt, aspectRatio);
                String url = zhipuImageClient.extractFirstImage(resp);
                if (url == null) {
                    String snippet = resp == null ? "null" : (resp.length() > 300 ? resp.substring(0, 300) : resp);
                    throw new BusinessException(500, "智谱图片生成失败: 未返回图片数据, 响应: " + snippet);
                }
                return persistIfBase64(url);
            }
            case VolcArkImageClient.PROVIDER: {
                // 火山方舟（Doubao Seedream）：本地参考图转 base64 内联，方舟无法访问 localhost/私有地址
                String inlineReference = videoStorageService.toInlineImage(referenceImage);
                if (referenceImage != null && !referenceImage.isBlank() && inlineReference == null) {
                    throw new BusinessException(400, "参考图已不可读取，请重新上传商品图后再生成");
                }
                String resp = volcArkImageClient.generateImage(modelName, prompt, aspectRatio, inlineReference);
                volcArkImageClient.validateResponse(resp);
                return resp;
            }
            default:
                throw new BusinessException(500, "不支持的图片生成provider: " + provider);
        }
    }

    /**
     * 智谱可能返回 base64 图片，统一落盘后返回可访问的 /files 地址。
     */
    private String persistIfBase64(String url) {
        if (url == null || !url.startsWith("data:image/")) {
            return url;
        }
        try {
            int comma = url.indexOf(',');
            if (comma < 0) {
                throw new BusinessException(500, "图片数据格式错误");
            }
            String meta = url.substring(0, comma);
            String ext = meta.contains("jpeg") || meta.contains("jpg") ? ".jpg" : ".png";
            byte[] bytes = Base64.getDecoder().decode(url.substring(comma + 1));
            String date = LocalDate.now().format(DATE_FMT);
            Path dir = Paths.get(storageProperties.getUploadDir(), "images", date);
            Files.createDirectories(dir);
            String filename = UUID.randomUUID().toString().replace("-", "") + ext;
            Files.write(dir.resolve(filename), bytes);
            return storageProperties.getAccessPrefix() + "/images/" + date + "/" + filename;
        } catch (Exception e) {
            log.error("保存base64图片失败", e);
            throw new BusinessException(500, "图片保存失败: " + e.getMessage());
        }
    }

    private SysLlmModel getModelConfig(String modelCode) {
        CacheEntry entry = cache.get(modelCode);
        if (entry != null && System.currentTimeMillis() < entry.expireAt) {
            return entry.model;
        }
        SysLlmModel model = sysLlmModelMapper.selectOne(new LambdaQueryWrapper<SysLlmModel>()
                .eq(SysLlmModel::getCode, modelCode)
                .eq(SysLlmModel::getEnabled, 1)
                .last("LIMIT 1"));
        if (model == null) {
            throw new BusinessException(500, "图片生成模型未配置或未启用: " + modelCode);
        }
        cache.put(modelCode, new CacheEntry(model, System.currentTimeMillis() + CACHE_TTL_MS));
        return model;
    }

    public void evictAll() {
        cache.clear();
    }

    private static class CacheEntry {
        final SysLlmModel model;
        final long expireAt;
        CacheEntry(SysLlmModel model, long expireAt) {
            this.model = model;
            this.expireAt = expireAt;
        }
    }
}
