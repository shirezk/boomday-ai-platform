package com.marketing.generator.service;

import com.marketing.generator.common.BusinessException;
import com.marketing.generator.dto.BatchGenerateResult;
import com.marketing.generator.dto.GenerateRequest;
import com.marketing.generator.dto.GenerateResult;
import com.marketing.generator.dto.ImageGenParams;
import com.marketing.generator.dto.LlmModelOptionVO;
import com.marketing.generator.dto.PlatformOption;
import com.marketing.generator.engine.GenerationEngine;
import com.marketing.generator.entity.SysLlmModel;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.BeanUtils;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

@Slf4j
@Service
public class GenerateFacade {

    @Value("${app.llm.default-model:deepseek-v4-flash}")
    private String defaultLlmModel;

    private static final Map<String, Integer> PLATFORM_WORD_LIMITS = Map.of(
            "小红书", 1000,
            "抖音", 500,
            "B站", 1500,
            "微信公众号", 1500,
            "微博", 140,
            "知乎", 1500
    );

    /**
     * 纯媒体生成平台（无需 LLM 文本生成与热点分析）
     */
    private static final Set<String> MEDIA_ONLY_PLATFORMS = Set.of("AI图片生成", "AI视频生成");

    private boolean requiresLlm(String platform) {
        return platform != null && !MEDIA_ONLY_PLATFORMS.contains(platform);
    }

    private final PermissionMapping permissionMapping;
    private final PermissionService permissionService;
    private final GenTaskService genTaskService;
    private final GenerationEngine generationEngine;
    private final UserLlmService userLlmService;
    private final LlmModelService llmModelService;
    private final PointsService pointsService;
    private final ImageDownloadService imageDownloadService;
    private final FeaturePointsService featurePointsService;
    private final BrandResearchService brandResearchService;
    private final ExperienceModeService experienceModeService;
    private final TaskRefundService taskRefundService;

    public GenerateFacade(PermissionMapping permissionMapping,
                          PermissionService permissionService,
                          GenTaskService genTaskService,
                          GenerationEngine generationEngine,
                          UserLlmService userLlmService,
                          LlmModelService llmModelService,
                          PointsService pointsService,
                          ImageDownloadService imageDownloadService,
                          FeaturePointsService featurePointsService,
                          BrandResearchService brandResearchService,
                          ExperienceModeService experienceModeService,
                          TaskRefundService taskRefundService) {
        this.permissionMapping = permissionMapping;
        this.permissionService = permissionService;
        this.genTaskService = genTaskService;
        this.generationEngine = generationEngine;
        this.userLlmService = userLlmService;
        this.llmModelService = llmModelService;
        this.pointsService = pointsService;
        this.imageDownloadService = imageDownloadService;
        this.featurePointsService = featurePointsService;
        this.brandResearchService = brandResearchService;
        this.experienceModeService = experienceModeService;
        this.taskRefundService = taskRefundService;
    }

    public GenerateResult generate(GenerateRequest req, Long userId) {
        normalizeBrand(req);
        normalizePlatform(req);
        ensurePlatformPermission(req, userId);
        // 体验模式每日限次：文本/图片/视频分别计数，与会员等级无关
        experienceModeService.checkAndCount(userId, resolveExperienceCategory(req));

        Long taskId = genTaskService.createTask(userId, req);

        if (requiresLlm(req.getPlatform())) {
            req.setLlmModel(resolveLlmModel(req, userId));
            userLlmService.checkModelAccess(userId, req.getLlmModel());
            SysLlmModel modelConfig = llmModelService.getEnabledByCode(req.getLlmModel());
            if (modelConfig == null) {
                throw new BusinessException(400, "模型未配置或未启用: " + req.getLlmModel());
            }
            // 按模型配置计费，未配置时回退到功能积分
            if (!featurePointsService.isFeatureEnabled("marketing:generate")) {
                throw new BusinessException(403, "该功能暂未开放");
            }
            int textCost = resolvePoints(modelConfig, "marketing:generate");
            if (textCost > 0) {
                pointsService.deduct(userId, textCost, taskId, "marketing:generate",
                        "生成内容消耗: " + req.getPlatform(), "marketing");
            }
        }

        if (req.getImageParams() != null && req.getWithImage() != null && req.getWithImage()) {
            ImageGenParams imgParams = req.getImageParams();
            if (imgParams.getModel() != null && !imgParams.getModel().isBlank()) {
                SysLlmModel imgModel = llmModelService.getEnabledByModelName(imgParams.getModel());
                if (imgModel != null) {
                    // 按图片模型配置计费，未配置时回退到功能积分
                    if (!featurePointsService.isFeatureEnabled("image:generate")) {
                        throw new BusinessException(403, "该功能暂未开放");
                    }
                    int imgUnitCost = resolvePoints(imgModel, "image:generate");
                    if (imgUnitCost > 0) {
                        int imgCount = imgParams.getN() != null && imgParams.getN() > 0 ? imgParams.getN() : 1;
                        int imgCost = imgUnitCost * imgCount;
                        pointsService.deduct(userId, imgCost, taskId, "image:generate",
                                "图片生成消耗: " + imgModel.getName() + " x" + imgCount, "marketing");
                    }
                }
            }
        }

        if (req.getVideoModel() != null && !req.getVideoModel().isBlank()) {
            SysLlmModel videoModelCfg = llmModelService.getEnabledByModelName(req.getVideoModel());
            if (videoModelCfg != null) {
                // 按视频模型配置计费，未配置时回退到功能积分
                if (!featurePointsService.isFeatureEnabled("video:generate")) {
                    throw new BusinessException(403, "该功能暂未开放");
                }
                int videoCost = resolvePoints(videoModelCfg, "video:generate");
                if (videoCost > 0) {
                    pointsService.deduct(userId, videoCost, taskId, "video:generate",
                            "视频生成消耗: " + videoModelCfg.getName(), "marketing");
                }
            }
        }

        // 生成前联网检索品牌信息并写入品牌上下文（失败静默降级，不阻断生成）
        BrandResearchService.Research brandResearch = requiresLlm(req.getPlatform())
                ? brandResearchService.enrich(req, userId)
                : BrandResearchService.Research.EMPTY;

        try {
            GenerateResult result = generationEngine.generate(req, userId, taskId);
            attachBrandResearch(result, brandResearch);
            // 视频脚本以分镜表为核心，按平台字数截断会把分镜表截掉，故不做字数限制
            if (!"video_script".equals(req.getTaskType())) {
                applyWordLimit(result, req.getPlatform());
            }
            // AI视频生成是异步任务，由 DouyinVideoService 内部管理任务状态，此处不标记成功
            boolean isAsyncVideo = "AI视频生成".equals(req.getPlatform())
                    && result != null && result.getTaskId() != null;
            if (!isAsyncVideo) {
                genTaskService.markSuccess(taskId, result);
            }
            if (result != null && result.getImageUrls() != null && !result.getImageUrls().isEmpty()) {
                imageDownloadService.downloadAndPersist(taskId, result.getImageUrls());
            }
            return result;
        } catch (Exception e) {
            genTaskService.markFailed(taskId, e.getMessage());
            try {
                taskRefundService.refundTask(taskId, userId, "生成失败");
            } catch (Exception refundError) {
                log.warn("生成失败退款异常 taskId={}: {}", taskId, refundError.getMessage());
            }
            throw e;
        }
    }

    /**
     * A3 一稿多平台批量生成：对每个平台复用 {@link #generate(GenerateRequest, Long)} 的完整单平台管线
     * （权限校验 / 计费 / 任务记录 / 引擎生成 / 平台化上下文注入），逐平台独立执行，
     * 单个平台失败不影响其他平台，结果按平台分组返回。
     */
    public BatchGenerateResult generateBatch(GenerateRequest req, Long userId) {
        List<String> platforms = req == null ? null : req.getPlatforms();
        if (platforms == null || platforms.isEmpty()) {
            throw new BusinessException(400, "platforms 不能为空");
        }
        BatchGenerateResult result = new BatchGenerateResult();
        for (String platform : platforms) {
            if (!StringUtils.hasText(platform)) {
                continue;
            }
            String trimmed = normalizePlatformName(platform.trim());
            try {
                GenerateRequest per = new GenerateRequest();
                BeanUtils.copyProperties(req, per);
                per.setPlatform(trimmed);
                per.setPlatforms(null);
                GenerateResult r = generate(per, userId);
                result.getSuccesses().put(trimmed, r);
                if (r != null && r.getTaskId() != null) {
                    result.getTaskIds().add(r.getTaskId());
                }
            } catch (Exception e) {
                result.getFailures().put(trimmed, e.getMessage());
            }
        }
        return result;
    }

    public List<PlatformOption> availablePlatforms(Long userId) {
        List<String> userCodes = permissionService.getPermissionCodesByUserId(userId);
        Set<String> codeSet = userCodes == null ? Set.of() : Set.copyOf(userCodes);
        // 向后兼容：拥有 user:marketing 总开关的用户，视为拥有全部营销平台权限
        boolean hasMarketingMaster = codeSet.contains("user:marketing");
        return PlatformOption.allOptions().stream()
                .filter(opt -> {
                    if (hasMarketingMaster && opt.getPermission().startsWith("user:marketing:")) {
                        return true;
                    }
                    return codeSet.contains(opt.getPermission());
                })
                .collect(Collectors.toList());
    }

    /**
     * A8 流式生成前置：完成与 {@link #generate} 一致的平台权限校验、任务创建与文本计费，
     * 返回任务ID与模型编码，供同步 SSE 端点直接走网关流式，不进入异步任务队列。
     */
    public StreamPrep prepareStream(GenerateRequest req, Long userId) {
        normalizeBrand(req);
        normalizePlatform(req);
        ensurePlatformPermission(req, userId);
        if (!requiresLlm(req.getPlatform())) {
            throw new BusinessException(400, "流式生成仅支持文本类平台");
        }
        if (Boolean.TRUE.equals(req.getWithImage()) || StringUtils.hasText(req.getVideoModel())) {
            throw new BusinessException(400, "流式生成暂不支持配图/视频，请使用异步生成接口");
        }
        req.setLlmModel(resolveLlmModel(req, userId));
        userLlmService.checkModelAccess(userId, req.getLlmModel());
        SysLlmModel modelConfig = llmModelService.getEnabledByCode(req.getLlmModel());
        if (modelConfig == null) {
            throw new BusinessException(400, "模型未配置或未启用: " + req.getLlmModel());
        }
        if (!featurePointsService.isFeatureEnabled("marketing:generate")) {
            throw new BusinessException(403, "该功能暂未开放");
        }
        // 流式生成固定为文本类，纳入体验模式文本限次
        experienceModeService.checkAndCount(userId, ExperienceModeService.CATEGORY_TEXT);
        Long taskId = genTaskService.createTask(userId, req);
        int textCost = resolvePoints(modelConfig, "marketing:generate");
        if (textCost > 0) {
            pointsService.deduct(userId, textCost, taskId, "marketing:generate",
                    "流式生成内容消耗: " + req.getPlatform(), "marketing");
        }
        // 富化同一个 req，异步流式执行时直接复用带联网信息的品牌上下文
        BrandResearchService.Research brandResearch = brandResearchService.enrich(req, userId);
        return new StreamPrep(taskId, req.getLlmModel(), brandResearch, userId);
    }

    /**
     * A8 流式生成前置结果。
     */
    public record StreamPrep(Long taskId, String modelCode,
                             BrandResearchService.Research brandResearch, Long userId) {

        public StreamPrep(Long taskId, String modelCode, BrandResearchService.Research brandResearch) {
            this(taskId, modelCode, brandResearch, null);
        }

        public StreamPrep(Long taskId, String modelCode) {
            this(taskId, modelCode, BrandResearchService.Research.EMPTY, null);
        }
    }

    /**
     * 解析本次生成使用的大模型：显式指定则沿用；未指定时优先使用全局默认模型，
     * 默认模型未授权时退化为该用户可用模型列表首项，避免因前端未选择模型直接失败。
     */
    private String resolveLlmModel(GenerateRequest req, Long userId) {
        if (StringUtils.hasText(req.getLlmModel())) {
            return req.getLlmModel();
        }
        if (StringUtils.hasText(defaultLlmModel) && userLlmService.hasModelAccess(userId, defaultLlmModel)) {
            return defaultLlmModel;
        }
        List<LlmModelOptionVO> available = userLlmService.getAvailableModels(userId);
        if (available != null && !available.isEmpty()) {
            return available.get(0).getCode();
        }
        throw new BusinessException(403, "当前账号未分配可用的大模型，请联系管理员");
    }

    /**
     * 把本次联网调研的来源挂到生成结果上，便于前端展示「已参考 N 条网络信息」。
     */
    private void attachBrandResearch(GenerateResult result, BrandResearchService.Research research) {
        if (result == null || research == null || !research.used()) {
            return;
        }
        result.setBrandSearchUsed(true);
        result.setBrandSearchSources(research.sources());
    }

    /**
     * 按平台与实际生成产物归类体验模式限次类别：视频优先，其次图片，其余为文本。
     */
    private String resolveExperienceCategory(GenerateRequest req) {
        if ("AI视频生成".equals(req.getPlatform()) || StringUtils.hasText(req.getVideoModel())) {
            return ExperienceModeService.CATEGORY_VIDEO;
        }
        if ("AI图片生成".equals(req.getPlatform()) || Boolean.TRUE.equals(req.getWithImage())) {
            return ExperienceModeService.CATEGORY_IMAGE;
        }
        return ExperienceModeService.CATEGORY_TEXT;
    }

    /**
     * 优先使用模型级积分（后台可为每个模型单独配置），未配置时回退到功能积分。
     */
    private int resolvePoints(SysLlmModel model, String featureCode) {
        if (model != null && model.getPointsCost() != null && model.getPointsCost() > 0) {
            return model.getPointsCost();
        }
        return featurePointsService.getCost(featureCode);
    }

    /**
     * 品牌兜底：AI 辅助等场景可能不携带品牌，统一按「通用」生成，避免直接 400。
     */
    private void normalizeBrand(GenerateRequest req) {
        if (req != null && !StringUtils.hasText(req.getBrand())) {
            req.setBrand("通用");
        }
    }

    /**
     * 平台名称归一：历史草稿/预填参数可能仍使用“公众号”，统一转换为后端标准平台名。
     */
    private void normalizePlatform(GenerateRequest req) {
        if (req != null) {
            req.setPlatform(normalizePlatformName(req.getPlatform()));
        }
    }

    private String normalizePlatformName(String platform) {
        return "公众号".equals(platform) ? "微信公众号" : platform;
    }

    private void ensurePlatformPermission(GenerateRequest req, Long userId) {
        String requiredPermission = permissionMapping.resolvePermission(
                req.getPlatform(), req.getVideoModel(), req.getWithImage());
        if (requiredPermission == null) {
            throw new BusinessException(400, "不支持的平台: " + req.getPlatform());
        }
        List<String> userCodes = permissionService.getPermissionCodesByUserId(userId);
        if (userCodes == null || !userCodes.contains(requiredPermission)) {
            // 向后兼容：拥有 user:marketing 总开关的用户，视为拥有全部营销平台权限
            boolean hasMarketingMaster = userCodes != null && userCodes.contains("user:marketing");
            if (!(hasMarketingMaster && requiredPermission.startsWith("user:marketing:"))) {
                throw new BusinessException(403,
                        "无权限访问该功能: " + permissionMapping.resolvePermissionLabel(requiredPermission));
            }
        }
    }

    /**
     * 依据平台字数上限对生成内容进行校验与截断。
     * 超过上限时在句子边界截断，避免截断在词语中间，并在结果中标注截断提示。
     */
    private void applyWordLimit(GenerateResult result, String platform) {
        if (result == null || platform == null || platform.isBlank()) {
            return;
        }
        Integer limit = PLATFORM_WORD_LIMITS.get(platform);
        if (limit == null || limit <= 0) {
            return;
        }
        boolean truncated = false;
        String content = result.getContent();
        if (content != null && content.length() > limit) {
            result.setContent(truncateAtSentenceBoundary(content, limit));
            truncated = true;
        }
        String scriptContent = result.getScriptContent();
        if (scriptContent != null && scriptContent.length() > limit) {
            result.setScriptContent(truncateAtSentenceBoundary(scriptContent, limit));
            truncated = true;
        }
        if (truncated) {
            result.setTruncated(true);
            result.setMessage("已截断至 " + limit + " 字");
        }
    }

    /**
     * 在不超过 limit 字符的前提下，优先在句子边界（。！？!?\n）截断；
     * 若句子边界离上限过远，回退到最近的标点（，、；,;:：）；找不到则在 limit 处硬截断。
     */
    private String truncateAtSentenceBoundary(String text, int limit) {
        if (text == null || text.length() <= limit) {
            return text;
        }
        String sentenceBounds = "。！？!?\n";
        String punctuations = "。！？!?\n，、；,;:：；";
        int minIndex = Math.max(0, limit / 2);
        int cut = -1;
        for (int i = limit - 1; i >= minIndex; i--) {
            if (sentenceBounds.indexOf(text.charAt(i)) >= 0) {
                cut = i + 1;
                break;
            }
        }
        if (cut <= 0) {
            for (int i = limit - 1; i >= minIndex; i--) {
                if (punctuations.indexOf(text.charAt(i)) >= 0) {
                    cut = i + 1;
                    break;
                }
            }
        }
        if (cut <= 0) {
            cut = limit;
        }
        return text.substring(0, cut);
    }
}
