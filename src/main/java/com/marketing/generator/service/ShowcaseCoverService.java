package com.marketing.generator.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.marketing.generator.common.BusinessException;
import com.marketing.generator.engine.XiaohongshuImageFlow;
import com.marketing.generator.entity.CaseLibrary;
import com.marketing.generator.entity.SysLlmModel;
import com.marketing.generator.mapper.CaseLibraryMapper;
import com.marketing.generator.mapper.SysLlmModelMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.util.List;

/**
 * 案例封面配图生成：调用后台已配置的图片模型，生成后回写 case_library.image_url。
 */
@Service
public class ShowcaseCoverService {

    private static final Logger log = LoggerFactory.getLogger(ShowcaseCoverService.class);

    private final CaseLibraryMapper caseLibraryMapper;
    private final SysLlmModelMapper sysLlmModelMapper;
    private final ImageDispatchService imageDispatchService;

    public ShowcaseCoverService(CaseLibraryMapper caseLibraryMapper,
                                SysLlmModelMapper sysLlmModelMapper,
                                ImageDispatchService imageDispatchService) {
        this.caseLibraryMapper = caseLibraryMapper;
        this.sysLlmModelMapper = sysLlmModelMapper;
        this.imageDispatchService = imageDispatchService;
    }

    public String generateCover(Long caseId, boolean force) {
        CaseLibrary item = caseLibraryMapper.selectById(caseId);
        if (item == null) {
            throw new BusinessException(404, "案例不存在");
        }
        if (!force && item.getImageUrl() != null && !item.getImageUrl().isBlank()) {
            return item.getImageUrl();
        }
        SysLlmModel model = resolveImageModel();
        String prompt = buildPrompt(item);
        String response = imageDispatchService.generateImage(model.getCode(), prompt, resolveAspectRatio(item.getPlatform()));
        String imageUrl = extractImageUrl(response);
        if (imageUrl == null || imageUrl.isBlank()) {
            throw new BusinessException(500, "案例配图生成失败，请稍后重试");
        }
        CaseLibrary update = new CaseLibrary();
        update.setId(caseId);
        update.setImageUrl(imageUrl);
        caseLibraryMapper.updateById(update);
        log.info("案例配图生成完成: caseId={}, model={}, url={}", caseId, model.getCode(), imageUrl);
        return imageUrl;
    }

    private SysLlmModel resolveImageModel() {
        SysLlmModel model = sysLlmModelMapper.selectOne(new LambdaQueryWrapper<SysLlmModel>()
                .eq(SysLlmModel::getModelType, "image")
                .eq(SysLlmModel::getEnabled, 1)
                .in(SysLlmModel::getProvider, "minimax_image", "zhipu_video")
                .orderByAsc(SysLlmModel::getId)
                .last("LIMIT 1"));
        if (model == null) {
            throw new BusinessException(500, "未配置可用的图片模型，请先在管理后台启用图片模型");
        }
        return model;
    }

    /**
     * 按平台选择封面比例：小红书 3:4，抖音/视频号 9:16，其余 16:9。
     */
    private String resolveAspectRatio(String platform) {
        if (platform == null) {
            return "16:9";
        }
        String p = platform.trim();
        if (p.contains("小红书")) {
            return "3:4";
        }
        if (p.contains("抖音") || p.contains("视频号") || p.contains("快手")) {
            return "9:16";
        }
        return "16:9";
    }

    private String buildPrompt(CaseLibrary item) {
        // 中文意图用于检索与审核，画面描述使用英文，提升图片模型遵循度
        StringBuilder sb = new StringBuilder("编辑推荐的社交平台内容封面，商业摄影质感，构图干净，主体突出。");
        sb.append("主题：").append(item.getTitle() == null ? "" : item.getTitle()).append("。");
        sb.append("平台：").append(item.getPlatform() == null ? "" : item.getPlatform()).append("。");
        if (item.getBrand() != null && !item.getBrand().isBlank()) {
            sb.append("品牌：").append(item.getBrand()).append("。");
        }
        if (item.getTags() != null && !item.getTags().isBlank()) {
            sb.append("关键词：").append(item.getTags().replace(",", "、")).append("。");
        }
        sb.append(" Visual: editorial social media cover, commercial photography, clean composition, ");
        sb.append("clear focal subject, natural lighting, premium color grading, high detail. ");
        sb.append("Do not render any text, letters, numbers, watermark, logo or QR code.");
        String prompt = sb.toString();
        return prompt.length() > 800 ? prompt.substring(0, 800) : prompt;
    }

    private String extractImageUrl(String response) {
        if (response == null || response.isBlank()) {
            return null;
        }
        String trimmed = response.trim();
        if (trimmed.startsWith("http://") || trimmed.startsWith("https://") || trimmed.startsWith("/files")) {
            return trimmed;
        }
        List<String> urls = XiaohongshuImageFlow.extractImageUrls(response);
        return urls.isEmpty() ? null : urls.get(0);
    }
}
