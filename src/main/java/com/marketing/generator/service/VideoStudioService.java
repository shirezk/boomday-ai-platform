package com.marketing.generator.service;

import cn.hutool.json.JSONArray;
import cn.hutool.json.JSONObject;
import cn.hutool.json.JSONUtil;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.marketing.generator.common.BusinessException;
import com.marketing.generator.dto.GenerateResult;
import com.marketing.generator.dto.TaskVO;
import com.marketing.generator.dto.VideoProductBrief;
import com.marketing.generator.dto.VideoScriptResponse;
import com.marketing.generator.entity.SysLlmModel;
import com.marketing.generator.entity.VideoProject;
import com.marketing.generator.entity.VideoRenderJob;
import com.marketing.generator.entity.VideoShot;
import com.marketing.generator.mapper.SysLlmModelMapper;
import com.marketing.generator.mapper.VideoProjectMapper;
import com.marketing.generator.mapper.VideoRenderJobMapper;
import com.marketing.generator.mapper.VideoShotMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Lazy;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * AI短视频工作室：项目 → 分镜 → 关键帧 → 分镜视频 → 合成成片。
 * 所有状态持久化，支持刷新恢复、单镜重试、失败退款。
 */
@Service
public class VideoStudioService {

    private static final Logger log = LoggerFactory.getLogger(VideoStudioService.class);

    private static final int DEFAULT_SCRIPT_COST = 2;
    private static final int DEFAULT_IMAGE_COST = 10;
    private static final int DEFAULT_VIDEO_COST = 120;
    private static final int DEFAULT_COMPOSE_COST = 25;
    /** 项目级状态轮询节流：同一项目 5 秒内只查一次第三方，避免前端 3 秒轮询打爆上游 */
    private static final long POLL_INTERVAL_MS = 5_000L;

    private final VideoProjectMapper projectMapper;
    private final VideoShotMapper shotMapper;
    private final VideoRenderJobMapper renderJobMapper;
    private final SysLlmModelMapper sysLlmModelMapper;
    private final VideoAgentService videoAgentService;
    private final VideoComposeService videoComposeService;
    private final VideoStorageService videoStorageService;
    private final PointsService pointsService;
    private final FeaturePointsService featurePointsService;
    private final MembershipBenefitService membershipBenefitService;
    private final GenTaskService genTaskService;
    private final VideoScriptGenerationService scriptGenerationService;

    private final Map<Long, Long> lastPollAt = new ConcurrentHashMap<>();

    public VideoStudioService(VideoProjectMapper projectMapper,
                              VideoShotMapper shotMapper,
                              VideoRenderJobMapper renderJobMapper,
                              SysLlmModelMapper sysLlmModelMapper,
                              VideoAgentService videoAgentService,
                              VideoComposeService videoComposeService,
                              VideoStorageService videoStorageService,
                              PointsService pointsService,
                              FeaturePointsService featurePointsService,
                              MembershipBenefitService membershipBenefitService,
                              GenTaskService genTaskService,
                              @Lazy VideoScriptGenerationService scriptGenerationService) {
        this.projectMapper = projectMapper;
        this.shotMapper = shotMapper;
        this.renderJobMapper = renderJobMapper;
        this.sysLlmModelMapper = sysLlmModelMapper;
        this.videoAgentService = videoAgentService;
        this.videoComposeService = videoComposeService;
        this.videoStorageService = videoStorageService;
        this.pointsService = pointsService;
        this.featurePointsService = featurePointsService;
        this.membershipBenefitService = membershipBenefitService;
        this.genTaskService = genTaskService;
        this.scriptGenerationService = scriptGenerationService;
    }

    // ==================== 项目 ====================

    public Map<String, Object> createProject(Long userId, Map<String, Object> body) {
        String topic = str(body.get("topic"));
        if (topic == null || topic.isBlank()) {
            throw new BusinessException(400, "视频主题不能为空");
        }
        VideoProject project = new VideoProject();
        project.setUserId(userId);
        project.setTitle(str(body.get("title")));
        project.setTopic(topic);
        project.setProductName(trimToNull(str(body.get("productName"))));
        project.setProductSellingPoints(trimToNull(str(body.get("productSellingPoints"))));
        project.setProductDescription(trimToNull(str(body.get("productDescription"))));
        project.setProductImagesJson(productImagesJson(readProductImages(body.get("productImages"))));
        project.setStatus("DRAFT");
        project.setProgress(0);
        project.setVideoModelId(longVal(body.get("videoModelId")));
        project.setImageModelId(longVal(body.get("imageModelId")));
        project.setLlmModelCode(str(body.get("llmModelCode")));
        project.setAspectRatio(defaultIfBlank(str(body.get("aspectRatio")), "9:16"));
        project.setTotalDuration(intVal(body.get("totalDuration"), 20));
        project.setConfigJson(buildConfig(body, null));
        project.setEstimatedPoints(estimatePoints(project));
        projectMapper.insert(project);
        return detail(userId, project.getId());
    }

    public List<Map<String, Object>> listProjects(Long userId) {
        List<VideoProject> projects = projectMapper.selectList(new LambdaQueryWrapper<VideoProject>()
                .eq(VideoProject::getUserId, userId)
                .orderByDesc(VideoProject::getId)
                .last("LIMIT 50"));
        List<Map<String, Object>> result = new ArrayList<>();
        for (VideoProject project : projects) {
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("id", project.getId());
            item.put("title", project.getTitle());
            item.put("topic", project.getTopic());
            item.put("status", project.getStatus());
            item.put("progress", project.getProgress());
            item.put("coverUrl", project.getCoverUrl());
            item.put("finalVideoUrl", project.getFinalVideoUrl());
            item.put("totalDuration", project.getTotalDuration());
            item.put("aspectRatio", project.getAspectRatio());
            item.put("createTime", project.getCreateTime());
            item.put("updateTime", project.getUpdateTime());
            result.add(item);
        }
        return result;
    }

    public Map<String, Object> detail(Long userId, Long projectId) {
        VideoProject project = requireOwned(projectId, userId);
        List<VideoShot> shots = listShots(projectId);
        VideoRenderJob job = latestRenderJob(projectId);
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("id", project.getId());
        result.put("title", project.getTitle());
        result.put("topic", project.getTopic());
        result.put("productName", project.getProductName());
        result.put("productSellingPoints", project.getProductSellingPoints());
        result.put("productDescription", project.getProductDescription());
        result.put("productImages", parseProductImages(project.getProductImagesJson()));
        result.put("status", project.getStatus());
        result.put("progress", project.getProgress());
        result.put("videoModelId", project.getVideoModelId());
        result.put("imageModelId", project.getImageModelId());
        result.put("llmModelCode", project.getLlmModelCode());
        result.put("aspectRatio", project.getAspectRatio());
        result.put("totalDuration", project.getTotalDuration());
        result.put("characterSetting", project.getCharacterSetting());
        result.put("coverUrl", project.getCoverUrl());
        result.put("finalVideoUrl", project.getFinalVideoUrl());
        result.put("errorMsg", project.getErrorMsg());
        result.put("estimatedPoints", project.getEstimatedPoints());
        result.put("consumedPoints", project.getConsumedPoints());
        result.put("config", parseConfig(project.getConfigJson()));
        result.put("script", parseConfig(project.getScriptJson()));
        result.put("shots", shots);
        result.put("renderJob", job);
        result.put("points", pointsService.getBalance(userId));
        result.put("createTime", project.getCreateTime());
        result.put("updateTime", project.getUpdateTime());
        return result;
    }

    public Map<String, Object> updateProject(Long userId, Long projectId, Map<String, Object> body) {
        VideoProject project = requireOwned(projectId, userId);
        if ("COMPOSING".equals(project.getStatus())) {
            throw new BusinessException(400, "成片合成中，暂不支持修改配置");
        }
        VideoProject update = new VideoProject();
        update.setId(projectId);
        if (body.get("title") != null) {
            update.setTitle(str(body.get("title")));
        }
        if (body.get("topic") != null) {
            update.setTopic(str(body.get("topic")));
        }
        if (body.get("videoModelId") != null) {
            Long newVideoModelId = longVal(body.get("videoModelId"));
            if (newVideoModelId != null && !newVideoModelId.equals(project.getVideoModelId())) {
                // 切换模型后查询会走新 provider，进行中的任务将无法轮询，需先等待结束
                Long running = shotMapper.selectCount(new LambdaQueryWrapper<VideoShot>()
                        .eq(VideoShot::getProjectId, projectId)
                        .in(VideoShot::getStatus, "VIDEO_QUEUED", "VIDEO_GENERATING"));
                if (running != null && running > 0) {
                    throw new BusinessException(400, "有镜头正在生成视频，请等待完成或失败后再切换视频模型");
                }
                update.setVideoModelId(newVideoModelId);
            }
        }
        if (body.get("imageModelId") != null) {
            update.setImageModelId(longVal(body.get("imageModelId")));
        }
        if (body.get("llmModelCode") != null) {
            update.setLlmModelCode(str(body.get("llmModelCode")));
        }
        if (body.get("aspectRatio") != null) {
            update.setAspectRatio(str(body.get("aspectRatio")));
        }
        if (body.get("totalDuration") != null) {
            update.setTotalDuration(intVal(body.get("totalDuration"), project.getTotalDuration()));
        }
        if (body.containsKey("productName")) {
            update.setProductName(trimToEmpty(str(body.get("productName"))));
        }
        if (body.containsKey("productSellingPoints")) {
            update.setProductSellingPoints(trimToEmpty(str(body.get("productSellingPoints"))));
        }
        if (body.containsKey("productDescription")) {
            update.setProductDescription(trimToEmpty(str(body.get("productDescription"))));
        }
        List<String> newProductImages = null;
        if (body.containsKey("productImages")) {
            newProductImages = readProductImages(body.get("productImages"));
            update.setProductImagesJson(productImagesJson(newProductImages));
        }
        update.setConfigJson(buildConfig(body, project.getConfigJson()));
        projectMapper.updateById(update);
        if (newProductImages != null) {
            cleanupShotProductRefs(projectId, newProductImages);
        }
        VideoProject fresh = projectMapper.selectById(projectId);
        VideoProject estimate = new VideoProject();
        estimate.setId(projectId);
        estimate.setEstimatedPoints(estimatePoints(fresh));
        projectMapper.updateById(estimate);
        return detail(userId, projectId);
    }

    // ==================== 分镜脚本 ====================

    /**
     * 提交分镜脚本生成任务：接口立即返回并置为 SCRIPT_GENERATING，
     * 后台生成完成后由前端轮询项目状态，自动进入分镜脚本页。
     */
    public Map<String, Object> startScriptGeneration(Long userId, Long projectId, Map<String, Object> body) {
        VideoProject project = requireOwned(projectId, userId);
        if ("SCRIPT_GENERATING".equals(project.getStatus())) {
            throw new BusinessException(409, "分镜脚本正在生成中，请稍候");
        }
        requireVideoModel(project.getVideoModelId());
        String llmModelCode = firstNonBlank(str(body.get("llmModelCode")), project.getLlmModelCode());
        if (llmModelCode == null || llmModelCode.isBlank()) {
            throw new BusinessException(400, "请先选择分镜脚本LLM模型");
        }
        // 先提交生成中状态，前端轮询即可展示进度；耗时的LLM调用放到后台线程
        updateStatus(project, "SCRIPT_GENERATING", 10, null);
        scriptGenerationService.generate(userId, projectId, new LinkedHashMap<>(body));
        return detail(userId, projectId);
    }

    /**
     * 后台执行分镜脚本生成：LLM 调用、分镜落库与扣费在同一事务内，失败整体回滚。
     */
    @Transactional(rollbackFor = Exception.class)
    public Map<String, Object> runScriptGeneration(Long userId, Long projectId, Map<String, Object> body) {
        VideoProject project = requireOwned(projectId, userId);
        SysLlmModel videoModel = requireVideoModel(project.getVideoModelId());
        JSONObject config = parseConfig(project.getConfigJson());
        String llmModelCode = firstNonBlank(str(body.get("llmModelCode")), project.getLlmModelCode());
        if (llmModelCode == null || llmModelCode.isBlank()) {
            throw new BusinessException(400, "请先选择分镜脚本LLM模型");
        }
        int totalDuration = intVal(body.get("totalDuration"), project.getTotalDuration() == null ? 20 : project.getTotalDuration());

        VideoProductBrief productBrief = buildProductBrief(project);
        VideoScriptResponse script = videoAgentService.analyzeTopic(
                userId,
                videoModel.getId(),
                project.getTopic(),
                totalDuration,
                llmModelCode,
                firstNonBlank(str(body.get("quality")), config.getStr("quality")),
                intVal(body.get("fps"), config.getInt("fps", videoModel.getVideoFpsDefault() == null ? 30 : videoModel.getVideoFpsDefault())),
                firstNonBlank(str(body.get("size")), config.getStr("size", videoModel.getVideoSizeDefault())),
                boolVal(body.get("withAudio"), config.getBool("withAudio", false)),
                productBrief
        );

        // 重新生成脚本时清空旧分镜，进入统一的可编辑状态
        shotMapper.delete(new LambdaQueryWrapper<VideoShot>().eq(VideoShot::getProjectId, projectId));
        List<String> productImages = parseProductImages(project.getProductImagesJson());
        // 商品模式下若模型漏掉商品标记，则默认所有镜头都带商品，保证商品图能参与生成
        boolean anyProductFocus = script.getShots().stream()
                .anyMatch(s -> Boolean.TRUE.equals(s.getProductFocus()));
        boolean productFallback = productBrief != null && !anyProductFocus;
        List<VideoShot> shots = new ArrayList<>();
        int no = 1;
        for (VideoScriptResponse.Shot s : script.getShots()) {
            boolean productFocus = Boolean.TRUE.equals(s.getProductFocus()) || productFallback;
            VideoShot shot = new VideoShot();
            shot.setProjectId(projectId);
            shot.setUserId(userId);
            shot.setShotKey(s.getShotId() == null || s.getShotId().isBlank() ? "shot_" + String.format("%03d", no) : s.getShotId());
            shot.setShotNo(no);
            shot.setDuration(s.getDuration() == null || s.getDuration() <= 0 ? 5 : s.getDuration());
            shot.setScene(s.getScene());
            shot.setLighting(s.getLighting());
            shot.setCharacters(s.getCharacters());
            shot.setObjects(s.getObjects());
            shot.setProductDetail(s.getProductDetail());
            shot.setProductFocus(productFocus ? 1 : 0);
            shot.setProductRefImage(productFocus && !productImages.isEmpty() ? productImages.get(0) : null);
            shot.setProductFirstFrame(0);
            shot.setBackground(s.getBackground());
            shot.setAction(s.getAction());
            shot.setNarration(s.getNarration());
            shot.setSubtitle(s.getSubtitle());
            shot.setImagePrompt(decorateProductPrompt(s.getImagePrompt(), project, productFocus));
            shot.setStatus("PENDING");
            shot.setPointsCost(0);
            shotMapper.insert(shot);
            shots.add(shot);
            no++;
        }

        VideoProject update = new VideoProject();
        update.setId(projectId);
        update.setStatus("SCRIPT_READY");
        update.setProgress(25);
        update.setTitle(project.getTitle() == null || project.getTitle().isBlank() ? script.getTitle() : project.getTitle());
        update.setScriptJson(JSONUtil.toJsonStr(script));
        update.setCharacterSetting(script.getCharacterSetting());
        update.setTotalDuration(script.getTotalDuration());
        update.setVideoModelId(videoModel.getId());
        update.setLlmModelCode(llmModelCode);
        update.setAspectRatio(defaultIfBlank(project.getAspectRatio(), "9:16"));
        update.setErrorMsg(null);
        update.setConfigJson(mergeConfig(project.getConfigJson(), body, script));
        projectMapper.updateById(update);

        int cost = costOrDefault("video:script", DEFAULT_SCRIPT_COST);
        charge(userId, cost, "分镜脚本生成", projectId);
        return detail(userId, projectId);
    }

    /**
     * 后台生成失败后恢复项目状态并记录错误信息。
     * 在生成事务回滚之后执行，避免状态与错误信息被一并回滚。
     */
    public void markScriptFailed(Long projectId, String message) {
        VideoProject project = projectMapper.selectById(projectId);
        if (project == null || !"SCRIPT_GENERATING".equals(project.getStatus())) {
            return;
        }
        boolean hasShots = !listShots(projectId).isEmpty();
        String error = message == null || message.isBlank() ? "分镜脚本生成失败" : message;
        if (error.length() > 500) {
            error = error.substring(0, 500);
        }
        updateStatus(project, hasShots ? "SCRIPT_READY" : "DRAFT", hasShots ? 25 : 0, error);
    }

    @Transactional
    public Map<String, Object> saveShots(Long userId, Long projectId, List<Map<String, Object>> shotPayload) {
        VideoProject project = requireOwned(projectId, userId);
        if (project.getStatus() != null
                && !"SCRIPT_READY".equals(project.getStatus())
                && !"FRAME_GENERATING".equals(project.getStatus())
                && !"FRAMES_READY".equals(project.getStatus())
                && !"PARTIAL_FAILED".equals(project.getStatus())) {
            throw new BusinessException(400, "当前项目状态不支持编辑分镜");
        }
        if (shotPayload == null || shotPayload.isEmpty()) {
            throw new BusinessException(400, "分镜不能为空");
        }
        List<VideoShot> existing = listShots(projectId);
        Map<Long, VideoShot> byId = new LinkedHashMap<>();
        for (VideoShot shot : existing) {
            byId.put(shot.getId(), shot);
        }
        int total = 0;
        for (int i = 0; i < shotPayload.size(); i++) {
            Map<String, Object> item = shotPayload.get(i);
            Long shotId = longVal(item.get("id"));
            VideoShot shot = shotId != null ? byId.get(shotId) : null;
            if (shot == null) {
                throw new BusinessException(400, "分镜不存在: " + shotId);
            }
            VideoShot update = new VideoShot();
            update.setId(shot.getId());
            update.setShotNo(i + 1);
            int duration = intVal(item.get("duration"), shot.getDuration() == null ? 5 : shot.getDuration());
            update.setDuration(duration);
            if (item.get("scene") != null) update.setScene(str(item.get("scene")));
            if (item.get("lighting") != null) update.setLighting(str(item.get("lighting")));
            if (item.get("characters") != null) update.setCharacters(str(item.get("characters")));
            if (item.get("objects") != null) update.setObjects(str(item.get("objects")));
            if (item.get("productDetail") != null) update.setProductDetail(str(item.get("productDetail")));
            if (item.get("productFocus") != null) update.setProductFocus(boolVal(item.get("productFocus"), false) ? 1 : 0);
            if (item.get("productFirstFrame") != null) {
                update.setProductFirstFrame(boolVal(item.get("productFirstFrame"), false) ? 1 : 0);
            }
            if (item.containsKey("productRefImage")) {
                String ref = trimToNull(str(item.get("productRefImage")));
                if (ref != null) {
                    List<String> productImages = parseProductImages(project.getProductImagesJson());
                    if (!productImages.contains(ref)) {
                        throw new BusinessException(400, "商品参考图不存在，请重新上传商品图");
                    }
                }
                update.setProductRefImage(ref == null ? "" : ref);
            }
            if (item.get("background") != null) update.setBackground(str(item.get("background")));
            if (item.get("action") != null) update.setAction(str(item.get("action")));
            if (item.get("narration") != null) update.setNarration(str(item.get("narration")));
            if (item.get("subtitle") != null) update.setSubtitle(str(item.get("subtitle")));
            if (item.get("imagePrompt") != null) update.setImagePrompt(str(item.get("imagePrompt")));
            if (item.get("imageTweakPrompt") != null) {
                update.setImageTweakPrompt(str(item.get("imageTweakPrompt")));
            }
            if (item.get("videoTweakPrompt") != null) {
                update.setVideoTweakPrompt(str(item.get("videoTweakPrompt")));
            }
            shotMapper.updateById(update);
            total += duration;
        }
        VideoProject update = new VideoProject();
        update.setId(projectId);
        update.setTotalDuration(total);
        projectMapper.updateById(update);
        return detail(userId, projectId);
    }

    // ==================== 关键帧 ====================

    public Map<String, Object> generateFrame(Long userId, Long projectId, Long shotId, Map<String, Object> body) {
        VideoProject project = requireOwned(projectId, userId);
        VideoShot shot = requireShot(projectId, shotId);
        SysLlmModel videoModel = requireVideoModel(project.getVideoModelId());
        JSONObject config = parseConfig(project.getConfigJson());
        String imageModelCode = firstNonBlank(str(body.get("imageModelCode")), config.getStr("imageModelCode"));
        if (imageModelCode == null || imageModelCode.isBlank()) {
            throw new BusinessException(400, "请先选择关键帧图片模型");
        }
        if (shot.getImagePrompt() == null || shot.getImagePrompt().isBlank()) {
            throw new BusinessException(400, "该分镜缺少生图提示词，请先编辑分镜");
        }

        VideoShot generating = new VideoShot();
        generating.setId(shotId);
        generating.setStatus("IMAGE_GENERATING");
        generating.setErrorMsg(null);
        shotMapper.updateById(generating);
        try {
            // 参考图优先级：显式指定 > 商品图（商品出镜镜头必须使用） > 人物连贯策略
            String referenceImage = trimToNull(str(body.get("referenceImage")));
            String productReference = null;
            if (referenceImage == null) {
                productReference = resolveProductReference(project, shot);
                referenceImage = firstNonBlank(productReference, resolveReferenceImage(project, config, shot));
            } else if (isTrue(shot.getProductFocus()) && isProductImage(project, referenceImage)) {
                productReference = referenceImage;
            }
            boolean hasProductImages = !parseProductImages(project.getProductImagesJson()).isEmpty();
            if (referenceImage != null && (productReference != null || hasProductImages)) {
                // 商品项目有参考图时必须交给支持参考图的模型，避免参考图被静默忽略导致商品/人物随机生成
                String effectiveModelCode = tryResolveReferenceCapableImageModel(imageModelCode);
                if (effectiveModelCode == null) {
                    if (productReference != null) {
                        throw new BusinessException(400,
                                "当前关键帧模型不支持商品参考图，请切换为 MiniMax 图片模型，或在分镜中开启「商品图作首帧」");
                    }
                    // 非商品镜头无可用参考图模型时保留原模型，仅依赖提示词保持一致性
                } else if (!effectiveModelCode.equals(imageModelCode)) {
                    imageModelCode = effectiveModelCode;
                    persistImageModelCode(projectId, config, effectiveModelCode);
                }
            }
            String prompt = decorateProductPrompt(shot.getImagePrompt(), project, isTrue(shot.getProductFocus()));
            if (isTrue(shot.getProductFocus())) {
                prompt = appendShotProductDetail(prompt, shot.getProductDetail());
            } else if (referenceImage != null) {
                prompt = appendCharacterConsistency(prompt);
            }
            prompt = appendNoTextHint(prompt);
            String imageTweak = body.containsKey("tweakPrompt")
                    ? trimToNull(str(body.get("tweakPrompt")))
                    : trimToNull(shot.getImageTweakPrompt());
            if (imageTweak != null) {
                prompt = prompt + "【用户微调】" + imageTweak;
            }
            if (body.containsKey("tweakPrompt")) {
                VideoShot tweakUpdate = new VideoShot();
                tweakUpdate.setId(shotId);
                tweakUpdate.setImageTweakPrompt(imageTweak == null ? "" : imageTweak);
                shotMapper.updateById(tweakUpdate);
            }
            String imageUrl = videoAgentService.generateShotPreviewImage(
                    videoModel.getId(),
                    imageModelCode,
                    prompt,
                    firstNonBlank(str(body.get("aspectRatio")), project.getAspectRatio()),
                    referenceImage);
            imageUrl = videoStorageService.downloadImage(shotId, imageUrl);
            VideoShot update = new VideoShot();
            update.setId(shotId);
            update.setImageUrl(imageUrl);
            update.setStatus("IMAGE_READY");
            update.setErrorMsg(null);
            shotMapper.updateById(update);

            // 关键帧按所选图片模型积分计费，未配置时回退到功能积分
            SysLlmModel keyframeModel = resolveModelByCode(imageModelCode);
            int cost = resolveModelCost(keyframeModel, "image:generate", DEFAULT_IMAGE_COST);
            charge(userId, cost, "分镜关键帧: " + shot.getShotKey(), projectId);

            refreshProjectStage(project);
            return detail(userId, projectId);
        } catch (BusinessException e) {
            markFrameFailed(shot, e.getMessage());
            refreshProjectStage(project);
            throw e;
        } catch (Exception e) {
            markFrameFailed(shot, "关键帧生成失败: " + e.getMessage());
            refreshProjectStage(project);
            throw new BusinessException(500, "关键帧生成失败: " + e.getMessage());
        }
    }

    /**
     * 关键帧失败：已有图片时保留原图和原状态，避免影响已生成的视频与后续重试；
     * 无图时标记 FAILED，便于前端展示失败原因并切换模型重试。
     */
    private void markFrameFailed(VideoShot shot, String message) {
        VideoShot update = new VideoShot();
        update.setId(shot.getId());
        update.setErrorMsg(message);
        boolean hasImage = shot.getImageUrl() != null && !shot.getImageUrl().isBlank();
        update.setStatus(hasImage ? shot.getStatus() : "FAILED");
        shotMapper.updateById(update);
    }

    // ==================== 分镜视频 ====================

    public Map<String, Object> submitShotVideo(Long userId, Long projectId, Long shotId, Map<String, Object> body) {
        VideoProject project = requireOwned(projectId, userId);
        VideoShot shot = requireShot(projectId, shotId);
        SysLlmModel videoModel = requireVideoModel(project.getVideoModelId());
        JSONObject config = parseConfig(project.getConfigJson());

        if (isVideoSubmitting(shot)) {
            throw new BusinessException(400, "该分镜正在生成视频，请勿重复提交");
        }
        boolean i2v = videoModel.getVideoI2vSupported() == null || videoModel.getVideoI2vSupported() == 1;
        boolean productFirstFrame = isTrue(shot.getProductFocus()) && isTrue(shot.getProductFirstFrame());
        if (!i2v && productFirstFrame) {
            throw new BusinessException(400, "当前视频模型不支持首帧图生视频，无法使用商品图作首帧");
        }
        if (i2v && !productFirstFrame && (shot.getImageUrl() == null || shot.getImageUrl().isBlank())) {
            throw new BusinessException(400, "请先生成该分镜的关键帧图片");
        }

        membershipBenefitService.requireFeature(userId, "video:agent");
        // 分镜视频按所选视频模型积分计费，未配置时回退到功能积分
        int cost = resolveModelCost(videoModel, "video:agent", DEFAULT_VIDEO_COST);
        Integer balance = pointsService.getBalance(userId);
        if (balance == null || balance < cost) {
            throw new BusinessException(400, "积分不足，需要" + cost + "积分");
        }

        VideoShot queued = new VideoShot();
        queued.setId(shotId);
        queued.setStatus("VIDEO_QUEUED");
        queued.setErrorMsg(null);
        queued.setThirdPartyTaskId(null);
        shotMapper.updateById(queued);

        try {
            String prompt = firstNonBlank(str(body.get("prompt")), shot.getImagePrompt());
            if (isTrue(shot.getProductFocus())) {
                // 商品镜头生成视频时继续锁定商品外观，避免只保证关键帧、视频阶段又变样
                prompt = decorateProductPrompt(prompt, project, true);
                prompt = appendShotProductDetail(prompt, shot.getProductDetail());
            }
            prompt = appendNoTextHint(prompt);
            String videoTweak = body.containsKey("tweakPrompt")
                    ? trimToNull(str(body.get("tweakPrompt")))
                    : trimToNull(shot.getVideoTweakPrompt());
            if (videoTweak != null) {
                prompt = prompt + "【用户微调】" + videoTweak;
            }
            String aspectRatio = firstNonBlank(str(body.get("aspectRatio")), project.getAspectRatio());
            String firstFrame = null;
            if (i2v) {
                if (productFirstFrame) {
                    String productImage = resolveProductFirstFrameImage(project, shot);
                    if (productImage == null) {
                        throw new BusinessException(400, "项目未上传商品图，请先上传商品图或关闭商品图作首帧");
                    }
                    // 商品图作首帧时按目标画幅等比缩放并补边，避免第三方尺寸/比例校验失败
                    firstFrame = videoStorageService.toInlineImage(productImage,
                            firstNonBlank(aspectRatio, "9:16"));
                    if (firstFrame == null) {
                        throw new BusinessException(400, "商品图已不可读取，请重新上传商品图");
                    }
                } else {
                    firstFrame = firstNonBlank(str(body.get("firstFrameImage")), shot.getImageUrl());
                    if (firstFrame != null && !firstFrame.isBlank()) {
                        // 第三方无法访问 localhost/私有地址，首帧统一转 base64 内联
                        firstFrame = videoStorageService.toInlineImage(firstFrame);
                        if (firstFrame == null) {
                            throw new BusinessException(400, "首帧图片已不可读取，请重新生成该分镜关键帧");
                        }
                    }
                }
            }
            String videoTaskId = videoAgentService.generateShotVideo(
                    videoModel.getId(),
                    shot.getShotKey(),
                    prompt,
                    intVal(body.get("duration"), shot.getDuration()),
                    aspectRatio,
                    firstNonBlank(str(body.get("quality")), config.getStr("quality", videoModel.getVideoQualityDefault())),
                    intVal(body.get("fps"), config.getInt("fps", videoModel.getVideoFpsDefault() == null ? 30 : videoModel.getVideoFpsDefault())),
                    firstNonBlank(str(body.get("size")), config.getStr("size", videoModel.getVideoSizeDefault())),
                    boolVal(body.get("withAudio"), config.getBool("withAudio", false)),
                    firstFrame);

            pointsService.deduct(userId, cost, null, "video:agent", "分镜视频: " + shot.getShotKey(), "video_studio");

            Long genTaskId = null;
            try {
                genTaskId = genTaskService.createSubTask(userId, "video_studio", "video_agent_video",
                        "AI短视频工作室", null, buildShotTaskDescription(project, shot), videoTaskId,
                        videoModel.getModelName() != null ? videoModel.getModelName() : videoModel.getCode());
            } catch (Exception e) {
                log.warn("创建分镜视频子任务失败: {}", e.getMessage());
            }

            VideoShot update = new VideoShot();
            update.setId(shotId);
            update.setStatus("VIDEO_GENERATING");
            update.setThirdPartyTaskId(videoTaskId);
            update.setGenTaskId(genTaskId);
            update.setPointsCost(cost);
            if (body.containsKey("tweakPrompt")) {
                update.setVideoTweakPrompt(videoTweak == null ? "" : videoTweak);
            }
            shotMapper.updateById(update);

            addConsumed(projectId, cost);
            refreshProjectStage(project);
            return detail(userId, projectId);
        } catch (BusinessException e) {
            markShotFailed(shotId, e.getMessage());
            refreshProjectStage(project);
            throw e;
        } catch (Exception e) {
            markShotFailed(shotId, "视频提交失败: " + e.getMessage());
            refreshProjectStage(project);
            throw new BusinessException(500, "视频提交失败: " + e.getMessage());
        }
    }

    public Map<String, Object> retryShotVideo(Long userId, Long projectId, Long shotId, Map<String, Object> body) {
        VideoProject project = requireOwned(projectId, userId);
        VideoShot shot = requireShot(projectId, shotId);
        if (isVideoSubmitting(shot)) {
            throw new BusinessException(400, "该分镜正在生成视频，请稍后");
        }
        VideoShot reset = new VideoShot();
        reset.setId(shotId);
        reset.setStatus("PENDING");
        reset.setErrorMsg(null);
        reset.setThirdPartyTaskId(null);
        reset.setVideoUrl(null);
        reset.setPointsCost(0);
        shotMapper.updateById(reset);
        return submitShotVideo(userId, projectId, shotId,
                body == null ? new LinkedHashMap<>() : new LinkedHashMap<>(body));
    }

    // ==================== 状态轮询 ====================

    public Map<String, Object> refreshProjectStatus(Long userId, Long projectId) {
        VideoProject project = requireOwned(projectId, userId);
        Long last = lastPollAt.get(projectId);
        long now = System.currentTimeMillis();
        boolean allowed = last == null || now - last >= POLL_INTERVAL_MS;

        List<VideoShot> shots = listShots(projectId);
        if (allowed && !"COMPOSING".equals(project.getStatus())) {
            boolean queried = false;
            for (VideoShot shot : shots) {
                if ("VIDEO_QUEUED".equals(shot.getStatus()) || "VIDEO_GENERATING".equals(shot.getStatus())) {
                    pollShot(project, shot);
                    queried = true;
                }
            }
            if (queried) {
                lastPollAt.put(projectId, now);
                refreshProjectStage(project);
            }
        }

        Map<String, Object> result = new LinkedHashMap<>();
        VideoProject fresh = projectMapper.selectById(projectId);
        result.put("id", fresh.getId());
        result.put("status", fresh.getStatus());
        result.put("progress", fresh.getProgress());
        result.put("finalVideoUrl", fresh.getFinalVideoUrl());
        result.put("coverUrl", fresh.getCoverUrl());
        result.put("errorMsg", fresh.getErrorMsg());
        result.put("points", pointsService.getBalance(userId));
        List<Map<String, Object>> shotStates = new ArrayList<>();
        for (VideoShot shot : shots) {
            Map<String, Object> state = new LinkedHashMap<>();
            state.put("id", shot.getId());
            state.put("shotKey", shot.getShotKey());
            state.put("shotNo", shot.getShotNo());
            state.put("status", shot.getStatus());
            state.put("imageUrl", shot.getImageUrl());
            state.put("videoUrl", shot.getVideoUrl());
            state.put("errorMsg", shot.getErrorMsg());
            shotStates.add(state);
        }
        result.put("shots", shotStates);
        result.put("renderJob", latestRenderJob(projectId));
        return result;
    }

    /**
     * 任务历史读取时校正分镜视频任务状态：未打开项目时也能反映已完成/失败的分镜。
     */
    public void reconcileShotTaskStatus(List<TaskVO> tasks) {
        if (tasks == null || tasks.isEmpty()) {
            return;
        }
        for (TaskVO task : tasks) {
            if (!"video_studio".equals(task.getModule()) || !"RUNNING".equals(task.getStatus())) {
                continue;
            }
            VideoShot shot = shotMapper.selectOne(new LambdaQueryWrapper<VideoShot>()
                    .eq(VideoShot::getGenTaskId, task.getId())
                    .last("LIMIT 1"));
            if (shot == null) {
                continue;
            }
            try {
                if ("VIDEO_READY".equals(shot.getStatus())) {
                    GenerateResult result = new GenerateResult();
                    result.setVideoUrl(shot.getVideoUrl());
                    result.setCoverUrl(shot.getCoverUrl());
                    genTaskService.markSuccess(task.getId(), result);
                    task.setStatus("SUCCESS");
                    task.setFinishTime(LocalDateTime.now());
                } else if ("FAILED".equals(shot.getStatus())) {
                    genTaskService.markFailed(task.getId(), shot.getErrorMsg());
                    task.setStatus("FAILED");
                    task.setErrorMsg(shot.getErrorMsg());
                    task.setFinishTime(LocalDateTime.now());
                }
            } catch (Exception e) {
                log.warn("校正分镜任务状态失败: genTaskId={}, error={}", task.getId(), e.getMessage());
            }
        }
    }

    private void pollShot(VideoProject project, VideoShot shot) {
        SysLlmModel videoModel = requireVideoModel(project.getVideoModelId());
        Map<String, Object> status = videoAgentService.queryVideoStatus(videoModel.getProvider(),
                shot.getThirdPartyTaskId(),
                videoModel.getModelName() != null ? videoModel.getModelName() : videoModel.getCode());
        String normalized = String.valueOf(status.get("status"));
        if ("success".equals(normalized)) {
            String remoteUrl = (String) status.get("videoUrl");
            String localUrl = videoStorageService.downloadVideo(shot.getId(), remoteUrl);
            VideoShot update = new VideoShot();
            update.setId(shot.getId());
            update.setVideoUrl(localUrl);
            update.setStatus("VIDEO_READY");
            update.setErrorMsg(null);
            String cover = (String) status.get("coverUrl");
            if (cover != null && !cover.isBlank()) {
                update.setCoverUrl(videoStorageService.downloadCover(shot.getId(), cover));
            }
            shotMapper.updateById(update);
            // 同步任务历史状态与结果，避免分镜任务长期停留在执行中
            if (shot.getGenTaskId() != null) {
                try {
                    GenerateResult result = new GenerateResult();
                    result.setVideoUrl(localUrl);
                    result.setCoverUrl(update.getCoverUrl());
                    genTaskService.markSuccess(shot.getGenTaskId(), result);
                } catch (Exception e) {
                    log.warn("回写分镜任务成功状态失败: genTaskId={}, error={}", shot.getGenTaskId(), e.getMessage());
                }
            }
            log.info("分镜视频生成完成: projectId={}, shotId={}", project.getId(), shot.getId());
        } else if ("failed".equals(normalized)) {
            String message = status.get("message") == null ? "第三方生成失败" : String.valueOf(status.get("message"));
            markShotFailed(shot.getId(), message);
            refundShot(project, shot, message);
            if (shot.getGenTaskId() != null) {
                try {
                    genTaskService.markFailed(shot.getGenTaskId(), message);
                } catch (Exception e) {
                    log.warn("回写分镜任务失败状态失败: genTaskId={}, error={}", shot.getGenTaskId(), e.getMessage());
                }
            }
        }
    }

    /** 任务历史展示用：包含项目、镜头序号与镜头内容，便于识别每个分镜任务 */
    private String buildShotTaskDescription(VideoProject project, VideoShot shot) {
        String projectName = defaultIfBlank(project.getTitle(), project.getTopic());
        if (projectName == null || projectName.isBlank()) {
            projectName = "未命名项目";
        }
        StringBuilder sb = new StringBuilder("项目：").append(projectName);
        if (project.getTopic() != null && !project.getTopic().isBlank()
                && !project.getTopic().equals(projectName)) {
            sb.append("｜主题：").append(project.getTopic());
        }
        sb.append("｜分镜 ").append(shot.getShotNo() == null ? shot.getShotKey() : shot.getShotNo());
        String detail = defaultIfBlank(shot.getScene(),
                defaultIfBlank(shot.getNarration(), defaultIfBlank(shot.getSubtitle(), shot.getImagePrompt())));
        if (detail != null && !detail.isBlank()) {
            detail = detail.replaceAll("\\s+", " ").trim();
            if (detail.length() > 80) {
                detail = detail.substring(0, 80) + "…";
            }
            sb.append("：").append(detail);
        }
        return sb.toString();
    }

    // ==================== 合成 ====================

    public Map<String, Object> compose(Long userId, Long projectId, Map<String, Object> body) {
        VideoProject project = requireOwned(projectId, userId);
        List<VideoShot> shots = listShots(projectId);
        if (shots.isEmpty()) {
            throw new BusinessException(400, "没有可合成的分镜");
        }
        for (VideoShot shot : shots) {
            if (shot.getVideoUrl() == null || shot.getVideoUrl().isBlank()) {
                throw new BusinessException(400, "分镜 " + shot.getShotNo() + " 还没有生成视频");
            }
        }
        if (!videoComposeService.isFfmpegAvailable()) {
            throw new BusinessException(500,
                    "服务器未安装ffmpeg，暂时无法合成成片。请安装ffmpeg或通过环境变量 FFMPEG_PATH 指定可执行文件路径；Docker 部署请重新构建后端镜像（已内置ffmpeg）");
        }
        int cost = costOrDefault("video:compose", DEFAULT_COMPOSE_COST);
        Integer balance = pointsService.getBalance(userId);
        if (balance == null || balance < cost) {
            throw new BusinessException(400, "积分不足，合成需要" + cost + "积分");
        }

        JSONObject config = parseConfig(project.getConfigJson());
        if (body != null) {
            for (String key : List.of("bgm", "transition", "subtitles", "cover")) {
                if (body.get(key) != null) {
                    config.set(key, body.get(key));
                }
            }
        }
        VideoRenderJob job = new VideoRenderJob();
        job.setProjectId(projectId);
        job.setUserId(userId);
        job.setStatus("PENDING");
        job.setStage("PENDING");
        job.setProgress(0);
        job.setConfigJson(config.toString());
        renderJobMapper.insert(job);

        VideoProject update = new VideoProject();
        update.setId(projectId);
        update.setStatus("COMPOSING");
        update.setProgress(90);
        update.setErrorMsg(null);
        projectMapper.updateById(update);

        pointsService.deduct(userId, cost, null, "video:compose", "短视频合成: " + projectId, "video_studio");
        addConsumed(projectId, cost);

        videoComposeService.composeAsync(job.getId());
        return detail(userId, projectId);
    }

    public Map<String, Object> share(Long userId, Long projectId) {
        VideoProject project = requireOwned(projectId, userId);
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("videoUrl", project.getFinalVideoUrl());
        result.put("coverUrl", project.getCoverUrl());
        result.put("title", project.getTitle());
        result.put("downloadable", project.getFinalVideoUrl() != null && !project.getFinalVideoUrl().isBlank());
        return result;
    }

    public void deleteProject(Long userId, Long projectId) {
        requireOwned(projectId, userId);
        shotMapper.delete(new LambdaQueryWrapper<VideoShot>().eq(VideoShot::getProjectId, projectId));
        renderJobMapper.delete(new LambdaQueryWrapper<VideoRenderJob>().eq(VideoRenderJob::getProjectId, projectId));
        projectMapper.deleteById(projectId);
    }

    // ==================== 内部工具 ====================

    private VideoProject requireOwned(Long projectId, Long userId) {
        VideoProject project = projectMapper.selectById(projectId);
        if (project == null) {
            throw new BusinessException(404, "项目不存在");
        }
        if (!project.getUserId().equals(userId)) {
            throw new BusinessException(403, "无权限访问该项目");
        }
        return project;
    }

    private SysLlmModel requireVideoModel(Long videoModelId) {
        if (videoModelId == null) {
            throw new BusinessException(400, "请先选择视频模型");
        }
        SysLlmModel model = sysLlmModelMapper.selectById(videoModelId);
        if (model == null) {
            throw new BusinessException(400, "视频模型不存在");
        }
        if (!"video".equals(model.getModelType())) {
            throw new BusinessException(400, "所选模型不是视频模型");
        }
        return model;
    }

    private VideoShot requireShot(Long projectId, Long shotId) {
        VideoShot shot = shotMapper.selectById(shotId);
        if (shot == null || !projectId.equals(shot.getProjectId())) {
            throw new BusinessException(404, "分镜不存在");
        }
        return shot;
    }

    private List<VideoShot> listShots(Long projectId) {
        return shotMapper.selectList(new LambdaQueryWrapper<VideoShot>()
                .eq(VideoShot::getProjectId, projectId)
                .orderByAsc(VideoShot::getShotNo));
    }

    private VideoRenderJob latestRenderJob(Long projectId) {
        return renderJobMapper.selectOne(new LambdaQueryWrapper<VideoRenderJob>()
                .eq(VideoRenderJob::getProjectId, projectId)
                .orderByDesc(VideoRenderJob::getId)
                .last("LIMIT 1"));
    }

    private void updateStatus(VideoProject project, String status, int progress, String errorMsg) {
        VideoProject update = new VideoProject();
        update.setId(project.getId());
        update.setStatus(status);
        update.setProgress(progress);
        update.setErrorMsg(errorMsg);
        projectMapper.updateById(update);
    }

    private void markShotFailed(Long shotId, String message) {
        VideoShot update = new VideoShot();
        update.setId(shotId);
        update.setStatus("FAILED");
        update.setErrorMsg(message == null ? "生成失败" : (message.length() > 900 ? message.substring(0, 900) : message));
        shotMapper.updateById(update);
    }

    /**
     * 根据分镜进度刷新项目状态与进度：无图→FRAME_GENERATING，全图→FRAMES_READY，全视频→SHOTS_READY。
     */
    private void refreshProjectStage(VideoProject project) {
        List<VideoShot> shots = listShots(project.getId());
        if (shots.isEmpty()) {
            return;
        }
        int total = shots.size();
        int imageReady = 0;
        int videoReady = 0;
        int videoRunning = 0;
        int failed = 0;
        int imageRunning = 0;
        for (VideoShot shot : shots) {
            if (shot.getImageUrl() != null && !shot.getImageUrl().isBlank()) {
                imageReady++;
            }
            if ("IMAGE_GENERATING".equals(shot.getStatus())) {
                imageRunning++;
            }
            if ("VIDEO_READY".equals(shot.getStatus())) {
                videoReady++;
            }
            if ("VIDEO_QUEUED".equals(shot.getStatus()) || "VIDEO_GENERATING".equals(shot.getStatus())) {
                videoRunning++;
            }
            if ("FAILED".equals(shot.getStatus())) {
                failed++;
            }
        }
        String status;
        int progress;
        if (videoReady == total) {
            status = "SHOTS_READY";
            progress = 95;
        } else if (videoRunning > 0) {
            status = "SHOT_GENERATING";
            progress = 45 + (int) (50.0 * videoReady / total);
        } else if (failed > 0) {
            status = "PARTIAL_FAILED";
            progress = 45 + (int) (50.0 * videoReady / total);
        } else if (imageReady == total) {
            status = "FRAMES_READY";
            progress = 45;
        } else if (imageRunning > 0 || imageReady > 0) {
            status = "FRAME_GENERATING";
            progress = 25 + (int) (20.0 * imageReady / total);
        } else {
            status = "SCRIPT_READY";
            progress = 25;
        }
        // 合成中/已完成不被降级覆盖
        VideoProject fresh = projectMapper.selectById(project.getId());
        if (fresh != null && ("COMPOSING".equals(fresh.getStatus()) || "SUCCESS".equals(fresh.getStatus()))) {
            return;
        }
        VideoProject update = new VideoProject();
        update.setId(project.getId());
        update.setStatus(status);
        update.setProgress(progress);
        projectMapper.updateById(update);
    }

    private boolean isVideoSubmitting(VideoShot shot) {
        return "VIDEO_QUEUED".equals(shot.getStatus()) || "VIDEO_GENERATING".equals(shot.getStatus());
    }

    private void refundShot(VideoProject project, VideoShot shot, String reason) {
        Integer cost = shot.getPointsCost();
        if (cost != null && cost > 0) {
            try {
                pointsService.recharge(project.getUserId(), cost, "视频生成失败退款: " + shot.getShotKey() + " " + reason,
                        null, "video_studio");
                VideoShot update = new VideoShot();
                update.setId(shot.getId());
                update.setPointsCost(0);
                shotMapper.updateById(update);
                addConsumed(project.getId(), -cost);
            } catch (Exception e) {
                log.warn("分镜失败退款异常: shotId={}, error={}", shot.getId(), e.getMessage());
            }
        }
    }

    private void charge(Long userId, int cost, String remark, Long projectId) {
        if (cost <= 0) {
            return;
        }
        pointsService.deduct(userId, cost, null, "video_studio", remark, "video_studio");
        addConsumed(projectId, cost);
    }

    private void addConsumed(Long projectId, int delta) {
        VideoProject project = projectMapper.selectById(projectId);
        if (project == null) {
            return;
        }
        VideoProject update = new VideoProject();
        update.setId(projectId);
        update.setConsumedPoints(Math.max(0, (project.getConsumedPoints() == null ? 0 : project.getConsumedPoints()) + delta));
        projectMapper.updateById(update);
    }

    private int costOrDefault(String featureCode, int fallback) {
        int cost = featurePointsService.getCost(featureCode);
        return cost > 0 ? cost : fallback;
    }

    /**
     * 模型级积分优先：视频/图片生成按所选大模型配置计费，未配置时回退到功能积分。
     */
    private int resolveModelCost(SysLlmModel model, String featureCode, int fallback) {
        if (model != null && model.getPointsCost() != null && model.getPointsCost() > 0) {
            return model.getPointsCost();
        }
        return costOrDefault(featureCode, fallback);
    }

    private SysLlmModel resolveModelByCode(String codeOrModelName) {
        if (codeOrModelName == null || codeOrModelName.isBlank()) {
            return null;
        }
        return sysLlmModelMapper.selectOne(new LambdaQueryWrapper<SysLlmModel>()
                .and(w -> w.eq(SysLlmModel::getCode, codeOrModelName)
                        .or().eq(SysLlmModel::getModelName, codeOrModelName))
                .last("LIMIT 1"));
    }

    private int estimatePoints(VideoProject project) {
        int script = costOrDefault("video:script", DEFAULT_SCRIPT_COST);
        int image = costOrDefault("image:generate", DEFAULT_IMAGE_COST);
        int video = costOrDefault("video:agent", DEFAULT_VIDEO_COST);
        int compose = costOrDefault("video:compose", DEFAULT_COMPOSE_COST);
        int shots = 4;
        if (project.getVideoModelId() != null) {
            SysLlmModel model = sysLlmModelMapper.selectById(project.getVideoModelId());
            if (model != null) {
                video = resolveModelCost(model, "video:agent", DEFAULT_VIDEO_COST);
                if (model.getVideoDuration() != null && model.getVideoDuration() > 0) {
                    int total = project.getTotalDuration() == null ? 20 : project.getTotalDuration();
                    shots = Math.max(1, (int) Math.ceil(total * 1.0 / model.getVideoDuration()));
                }
            }
        }
        return script + shots * (image + video) + compose;
    }

    private String resolveReferenceImage(VideoProject project, JSONObject config, VideoShot shot) {
        String consistency = config.getStr("consistency", "chain");
        if ("none".equalsIgnoreCase(consistency)) {
            return null;
        }
        if ("upload".equalsIgnoreCase(consistency)) {
            return config.getStr("characterImage");
        }
        List<VideoShot> shots = listShots(project.getId());
        for (VideoShot s : shots) {
            if (s.getId().equals(shot.getId())) {
                break;
            }
            if (s.getImageUrl() != null && !s.getImageUrl().isBlank()) {
                return s.getImageUrl();
            }
        }
        return null;
    }

    // ==================== 商品视频辅助 ====================

    private VideoProductBrief buildProductBrief(VideoProject project) {
        VideoProductBrief brief = new VideoProductBrief();
        brief.setName(project.getProductName());
        brief.setSellingPoints(project.getProductSellingPoints());
        brief.setDescription(project.getProductDescription());
        brief.setImageCount(parseProductImages(project.getProductImagesJson()).size());
        return brief.hasContent() ? brief : null;
    }

    private static final String PRODUCT_LOCK_MARKER = "【商品一致性】";
    private static final String SHOT_DETAIL_MARKER = "【本镜商品细节】";
    private static final String CHARACTER_LOCK_MARKER = "【人物一致性】";
    private static final String NO_TEXT_MARKER = "【文字控制】";

    /**
     * 抑制AI生图/生视频的乱码文字：除商品包装以参考图为准外，画面不要生成任何文字。
     */
    private String appendNoTextHint(String prompt) {
        if (prompt.contains(NO_TEXT_MARKER)) {
            return prompt;
        }
        return prompt + NO_TEXT_MARKER
                + "画面中不要出现任何文字、字母、数字、字幕、水印或乱码；商品包装上的文字以参考图为准，不要自行生成或改写文字";
    }

    /**
     * 商品出镜镜头追加商品一致性约束：即使没有填写商品描述，只要上传了商品图也要锁住商品外观。
     */
    private String decorateProductPrompt(String imagePrompt, VideoProject project, boolean productFocus) {
        String prompt = imagePrompt == null ? "" : imagePrompt.trim();
        if (!productFocus) {
            return prompt;
        }
        List<String> images = parseProductImages(project.getProductImagesJson());
        String name = trimToNull(project.getProductName());
        String description = trimToNull(project.getProductDescription());
        String sellingPoints = trimToNull(project.getProductSellingPoints());
        if (images.isEmpty() && name == null && description == null && sellingPoints == null) {
            return prompt;
        }
        if (prompt.contains(PRODUCT_LOCK_MARKER)) {
            return prompt;
        }
        StringBuilder sb = new StringBuilder(prompt);
        if (!prompt.isEmpty() && "，。；,.;!！?？".indexOf(prompt.charAt(prompt.length() - 1)) < 0) {
            sb.append('。');
        }
        sb.append(PRODUCT_LOCK_MARKER);
        if (name != null) {
            sb.append("商品名称：").append(name).append("；");
        }
        if (description != null) {
            sb.append("商品外观：").append(description).append("；");
        }
        if (sellingPoints != null) {
            sb.append("核心卖点：")
                    .append(sellingPoints.replace("\r", " ").replace("\n", "、"))
                    .append("；");
        }
        sb.append("画面中的商品必须与参考图中的商品完全一致，保持颜色、材质、形状、包装和文字不变，不要重新设计或替换商品");
        return sb.toString();
    }

    private String appendShotProductDetail(String prompt, String productDetail) {
        String detail = trimToNull(productDetail);
        if (detail == null || prompt.contains(SHOT_DETAIL_MARKER)) {
            return prompt;
        }
        return prompt + SHOT_DETAIL_MARKER + detail;
    }

    private String appendCharacterConsistency(String prompt) {
        if (prompt.contains(CHARACTER_LOCK_MARKER)) {
            return prompt;
        }
        return prompt + CHARACTER_LOCK_MARKER + "保持人物外貌、发型、服装与参考图中的角色一致";
    }

    /**
     * 商品出镜镜头的参考图；未选择或引用失效时回退主图，保证商品镜头一定使用商品图。
     */
    private String resolveProductReference(VideoProject project, VideoShot shot) {
        if (!isTrue(shot.getProductFocus())) {
            return null;
        }
        List<String> images = parseProductImages(project.getProductImagesJson());
        if (images.isEmpty()) {
            return null;
        }
        String ref = shot.getProductRefImage();
        if (ref != null && !ref.isBlank() && images.contains(ref)) {
            return ref;
        }
        return images.get(0);
    }

    private boolean isProductImage(VideoProject project, String url) {
        return url != null && parseProductImages(project.getProductImagesJson()).contains(url);
    }

    /**
     * 参考图需要支持图生图的模型；当前仅 MiniMax 图片通道支持，未支持时尝试自动切换。
     * 返回 null 表示没有可用的参考图模型。
     */
    private String tryResolveReferenceCapableImageModel(String imageModelCode) {
        SysLlmModel selected = sysLlmModelMapper.selectOne(new LambdaQueryWrapper<SysLlmModel>()
                .eq(SysLlmModel::getCode, imageModelCode)
                .last("LIMIT 1"));
        if (selected == null || "minimax_image".equals(selected.getProvider())) {
            return imageModelCode;
        }
        SysLlmModel fallback = sysLlmModelMapper.selectOne(new LambdaQueryWrapper<SysLlmModel>()
                .eq(SysLlmModel::getModelType, "image")
                .eq(SysLlmModel::getEnabled, 1)
                .eq(SysLlmModel::getProvider, "minimax_image")
                .orderByAsc(SysLlmModel::getSortOrder)
                .last("LIMIT 1"));
        if (fallback == null || fallback.getCode() == null || fallback.getCode().isBlank()) {
            return null;
        }
        log.info("关键帧模型 {} 不支持参考图，自动切换为 {} 以保持画面一致",
                imageModelCode, fallback.getCode());
        return fallback.getCode();
    }

    private void persistImageModelCode(Long projectId, JSONObject config, String imageModelCode) {
        config.set("imageModelCode", imageModelCode);
        VideoProject update = new VideoProject();
        update.setId(projectId);
        update.setConfigJson(config.toString());
        projectMapper.updateById(update);
    }

    private String resolveProductFirstFrameImage(VideoProject project, VideoShot shot) {
        List<String> images = parseProductImages(project.getProductImagesJson());
        if (images.isEmpty()) {
            return null;
        }
        String ref = shot.getProductRefImage();
        return ref != null && images.contains(ref) ? ref : images.get(0);
    }

    private void cleanupShotProductRefs(Long projectId, List<String> images) {
        for (VideoShot shot : listShots(projectId)) {
            String ref = shot.getProductRefImage();
            if (ref == null || ref.isBlank() || images.contains(ref)) {
                continue;
            }
            VideoShot update = new VideoShot();
            update.setId(shot.getId());
            update.setProductRefImage(images.isEmpty() ? "" : images.get(0));
            shotMapper.updateById(update);
        }
    }

    private List<String> readProductImages(Object raw) {
        List<String> images = new ArrayList<>();
        if (raw == null) {
            return images;
        }
        if (!(raw instanceof List)) {
            throw new BusinessException(400, "商品图格式不正确");
        }
        for (Object item : (List<?>) raw) {
            String url = item == null ? null : String.valueOf(item).trim();
            if (url == null || url.isBlank()) {
                continue;
            }
            if (!videoStorageService.isProductImageUrl(url)) {
                throw new BusinessException(400, "商品图地址不合法，请重新上传");
            }
            if (!images.contains(url)) {
                images.add(url);
            }
        }
        if (images.size() > 3) {
            throw new BusinessException(400, "商品图最多上传3张");
        }
        return images;
    }

    private String productImagesJson(List<String> images) {
        return images == null || images.isEmpty() ? "" : JSONUtil.toJsonStr(images);
    }

    private List<String> parseProductImages(String json) {
        List<String> images = new ArrayList<>();
        if (json == null || json.isBlank()) {
            return images;
        }
        try {
            JSONArray array = JSONUtil.parseArray(json);
            for (Object item : array) {
                if (item != null && !String.valueOf(item).isBlank()) {
                    images.add(String.valueOf(item));
                }
            }
        } catch (Exception e) {
            log.warn("商品图列表解析失败: {}", e.getMessage());
        }
        return images;
    }

    private static boolean isTrue(Integer value) {
        return value != null && value == 1;
    }

    private static String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    private static String trimToEmpty(String value) {
        return value == null ? "" : value.trim();
    }

    private String buildConfig(Map<String, Object> body, String existingJson) {
        JSONObject config = parseConfig(existingJson);
        for (String key : List.of("imageModelCode", "quality", "fps", "size", "withAudio", "style", "platform",
                "subtitles", "bgm", "transition", "consistency", "characterImage", "narration", "voiceCode")) {
            if (body.get(key) != null) {
                config.set(key, body.get(key));
            }
        }
        if (body.get("config") instanceof Map) {
            JSONObject nested = JSONUtil.parseObj(body.get("config"));
            for (String key : nested.keySet()) {
                config.set(key, nested.get(key));
            }
        }
        return config.toString();
    }

    private String mergeConfig(String existingJson, Map<String, Object> body, VideoScriptResponse script) {
        JSONObject config = parseConfig(existingJson);
        for (String key : List.of("imageModelCode", "quality", "fps", "size", "withAudio", "subtitles", "bgm",
                "transition", "consistency", "narration", "voiceCode")) {
            if (body.get(key) != null) {
                config.set(key, body.get(key));
            }
        }
        if (script.getVideoParams() != null) {
            if (config.get("quality") == null) {
                config.set("quality", script.getVideoParams().getQuality());
            }
            if (config.get("fps") == null) {
                config.set("fps", script.getVideoParams().getFps());
            }
            if (config.get("size") == null) {
                config.set("size", script.getVideoParams().getSize());
            }
        }
        return config.toString();
    }

    private JSONObject parseConfig(String json) {
        if (json == null || json.isBlank()) {
            return new JSONObject();
        }
        try {
            return JSONUtil.parseObj(json);
        } catch (Exception e) {
            return new JSONObject();
        }
    }

    private static String str(Object value) {
        return value == null ? null : String.valueOf(value);
    }

    private static String firstNonBlank(String a, String b) {
        if (a != null && !a.isBlank()) {
            return a;
        }
        return b;
    }

    private static String defaultIfBlank(String value, String fallback) {
        return value == null || value.isBlank() ? fallback : value;
    }

    private static Long longVal(Object value) {
        if (value == null) {
            return null;
        }
        try {
            return Long.valueOf(String.valueOf(value));
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private static int intVal(Object value, Integer fallback) {
        if (value == null) {
            return fallback == null ? 0 : fallback;
        }
        try {
            return Integer.parseInt(String.valueOf(value));
        } catch (NumberFormatException e) {
            return fallback == null ? 0 : fallback;
        }
    }

    private static Boolean boolVal(Object value, Boolean fallback) {
        if (value == null) {
            return fallback;
        }
        return Boolean.valueOf(String.valueOf(value));
    }
}
