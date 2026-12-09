package com.marketing.generator.service;

import cn.hutool.json.JSONArray;
import cn.hutool.json.JSONObject;
import cn.hutool.json.JSONUtil;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.marketing.generator.common.BusinessException;
import com.marketing.generator.dto.VideoProductBrief;
import com.marketing.generator.dto.VideoScriptResponse;
import com.marketing.generator.dto.VideoScriptResponse.Shot;
import com.marketing.generator.engine.PromptPolicy;
import com.marketing.generator.entity.GenTaskResult;
import com.marketing.generator.entity.SysLlmModel;
import com.marketing.generator.integration.CogVideoXClient;
import com.marketing.generator.integration.MinimaxMediaClient;
import com.marketing.generator.mapper.GenTaskResultMapper;
import com.marketing.generator.mapper.SysLlmModelMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Service
public class VideoAgentService {

    private static final Logger log = LoggerFactory.getLogger(VideoAgentService.class);

    private static final int MAX_RETRY_COUNT = 3;
    private static final long RETRY_DELAY_MS = 5000;

    private static final String SCRIPT_ANALYSIS_SYSTEM =
            "你是一个专业的视频分镜脚本师，擅长分析内容并输出结构化的分镜脚本。\n" +
            "输出要求：仅输出一个JSON对象，禁止输出解释文字、禁止输出代码块标记。\n" +
            "JSON字段：\n" +
            "- title：脚本标题（字符串，20字以内）\n" +
            "- description：脚本描述（字符串，50字以内）\n" +
            "- characterSetting：统一角色设定（字符串，详细描述主要人物的外貌特征，所有分镜共享同一人物形象。例如：'年轻女性，约25岁，长直黑发披肩，瓜子脸，大眼睛，皮肤白皙，身穿白色短袖连衣裙'。必须包含：性别、年龄段、发型发色、脸型、肤色、服装。此字段确保后续AI生图时人物形象一致）\n" +
            "- shots：分镜数组，每个分镜包含：\n" +
            "  * shotId：分镜唯一标识（字符串，如 shot_001）\n" +
            "  * number：分镜编号（整数）\n" +
            "  * duration：时长（整数，秒）\n" +
            "  * scene：场景类型（字符串，如'近景特写'、'中景'、'全景'、'特写'）\n" +
            "  * lighting：光影描述（字符串，如'明亮自然光，从右侧打光'）\n" +
            "  * characters：人物描述（字符串，必须与characterSetting保持一致，可补充该分镜特定的动作或表情）\n" +
            "  * objects：物品描述（字符串，如'防晒霜瓶，白色包装'）\n" +
            "  * background：背景描述（字符串，如'明亮的卧室窗边'）\n" +
            "  * action：动作描述（字符串，如'女生拿起防晒霜，展示产品正面'）\n" +
            "  * narration：口播文案（字符串）\n" +
            "  * subtitle：字幕（字符串）\n" +
            "  * imagePrompt：用于AI生图的英文提示词（字符串，必须包含characterSetting中的外貌特征，确保人物形象一致。详细描述画面内容、风格、光影；不要要求生成文字、字幕、水印，避免生图乱码）\n" +
            PromptPolicy.COMPLIANCE + "\n" +
            PromptPolicy.OUTPUT_LANGUAGE;

    private static final String SCRIPT_ANALYSIS_USER =
            "主题：{topic}\n" +
            "视频总时长：{totalDuration}秒\n" +
            "单镜头最大时长：{maxShotDuration}秒\n" +
            "视频宽高比：{aspectRatio}\n\n" +
            "请根据上述主题生成一个结构化的分镜脚本。\n" +
            "要求：\n" +
            "1. 分镜总时长必须等于或接近{totalDuration}秒，但不能超过\n" +
            "2. 每个分镜的时长不能超过{maxShotDuration}秒（受视频生成模型单镜头限制）\n" +
            "3. 合理分配每个分镜的时长，确保叙事流畅、节奏合理\n" +
            "4. 每个分镜必须包含所有必需字段\n" +
            "5. characterSetting必须详细定义人物外貌特征，所有分镜共享同一人物形象\n" +
            "6. 每个分镜的characters字段必须与characterSetting一致，确保人物连贯\n" +
            "7. imagePrompt必须包含characterSetting中的外貌特征，用于AI生图时保持人物一致\n" +
            "8. imagePrompt 中不要要求生成文字、字幕、logo、水印或包装文字，避免AI生图出现乱码\n";

    /** 商品视频模式：不强制人物设定，围绕商品卖点/细节/场景组织分镜 */
    private static final String PRODUCT_SCRIPT_SYSTEM =
            "你是一个专业的电商短视频分镜脚本师，擅长围绕商品卖点设计分镜脚本。\n" +
            "输出要求：仅输出一个JSON对象，禁止输出解释文字、禁止输出代码块标记。\n" +
            "JSON字段：\n" +
            "- title：脚本标题（字符串，20字以内）\n" +
            "- description：脚本描述（字符串，50字以内）\n" +
            "- characterSetting：出镜人物设定（字符串；如无人物可为空字符串，如有则描述外貌并保持全片一致）\n" +
            "- shots：分镜数组，每个分镜包含：\n" +
            "  * shotId：分镜唯一标识（字符串，如 shot_001）\n" +
            "  * number：分镜编号（整数）\n" +
            "  * duration：时长（整数，秒）\n" +
            "  * scene：场景类型（字符串，如'近景特写'、'中景'、'全景'、'特写'）\n" +
            "  * lighting：光影描述（字符串）\n" +
            "  * characters：人物描述（字符串，可为空；有则与characterSetting一致）\n" +
            "  * objects：物品描述（字符串，包含商品时写明商品名称）\n" +
            "  * background：背景描述（字符串）\n" +
            "  * action：动作描述（字符串）\n" +
            "  * narration：口播文案（字符串）\n" +
            "  * subtitle：字幕（字符串）\n" +
            "  * productFocus：该镜头是否以商品为主角（布尔值）\n" +
            "  * productDetail：该镜头要展示的商品细节（字符串，如'按压泵头特写'；非商品镜头为空字符串）\n" +
            "  * imagePrompt：用于AI生图的英文提示词（必须包含商品外观描述，明确商品颜色/形状/包装文字不得改变；不要要求生成文字、字幕或水印，包装文字以商品参考图为准）\n" +
            PromptPolicy.COMPLIANCE + "\n" +
            PromptPolicy.OUTPUT_LANGUAGE;

    private static final String PRODUCT_SCRIPT_USER =
            "视频主题：{topic}\n" +
            "商品名称：{productName}\n" +
            "核心卖点（每行一条）：{sellingPoints}\n" +
            "商品外观（颜色/材质/包装/形状）：{productDescription}\n" +
            "商品参考图：{productImageCount} 张（商品出镜镜头的关键帧会以商品图作为参考图）\n" +
            "视频总时长：{totalDuration}秒\n" +
            "单镜头最大时长：{maxShotDuration}秒\n" +
            "视频宽高比：{aspectRatio}\n\n" +
            "请围绕该商品生成一个结构化的分镜脚本。\n" +
            "要求：\n" +
            "1. 分镜总时长必须等于或接近{totalDuration}秒，但不能超过\n" +
            "2. 每个分镜的时长不能超过{maxShotDuration}秒（受视频生成模型单镜头限制）\n" +
            "3. 分镜必须覆盖：商品亮相、核心卖点展示（每个卖点至少1个镜头）、细节特写、使用场景/效果、结尾引导\n" +
            "4. 至少一半镜头 productFocus=true，productDetail 必须具体（如'瓶身磨砂质感特写'）\n" +
            "5. imagePrompt 必须包含商品外观描述，确保生图不改变商品颜色/形状/包装文字；商品镜头要有清晰的产品主体\n" +
            "5.1 不要在画面中要求生成文字、字幕、水印或额外包装文字，包装文字以商品参考图为准，避免生图乱码\n" +
            "6. characters 可为空；如出现人物，characterSetting 必须描述其外貌并保持全片一致\n";

    private final SysLlmModelMapper sysLlmModelMapper;
    private final LlmDispatchService llmDispatchService;
    private final ImageDispatchService imageDispatchService;
    private final MinimaxMediaClient minimaxMediaClient;
    private final CogVideoXClient cogVideoXClient;
    private final GenTaskService genTaskService;
    private final FeaturePointsService featurePointsService;
    private final GenTaskResultMapper genTaskResultMapper;

    public VideoAgentService(SysLlmModelMapper sysLlmModelMapper,
                             LlmDispatchService llmDispatchService,
                             ImageDispatchService imageDispatchService,
                             MinimaxMediaClient minimaxMediaClient,
                             CogVideoXClient cogVideoXClient,
                             GenTaskService genTaskService,
                             FeaturePointsService featurePointsService,
                             GenTaskResultMapper genTaskResultMapper) {
        this.sysLlmModelMapper = sysLlmModelMapper;
        this.llmDispatchService = llmDispatchService;
        this.imageDispatchService = imageDispatchService;
        this.minimaxMediaClient = minimaxMediaClient;
        this.cogVideoXClient = cogVideoXClient;
        this.genTaskService = genTaskService;
        this.featurePointsService = featurePointsService;
        this.genTaskResultMapper = genTaskResultMapper;
    }

    public VideoScriptResponse analyzeTopic(Long userId, Long videoModelId, String topic, Integer totalDuration, String llmModelCode,
                                             String quality, Integer fps, String size, Boolean withAudio) {
        return analyzeTopic(userId, videoModelId, topic, totalDuration, llmModelCode, quality, fps, size, withAudio, null);
    }

    public VideoScriptResponse analyzeTopic(Long userId, Long videoModelId, String topic, Integer totalDuration, String llmModelCode,
                                             String quality, Integer fps, String size, Boolean withAudio,
                                             VideoProductBrief product) {
        SysLlmModel videoModel = sysLlmModelMapper.selectById(videoModelId);
        if (videoModel == null) {
            throw new BusinessException(400, "视频模型不存在");
        }
        if (!"video".equals(videoModel.getModelType())) {
            throw new BusinessException(400, "不是视频模型");
        }
        if (videoModel.getVideoDuration() == null || videoModel.getVideoDuration() <= 0) {
            throw new BusinessException(400, "视频模型未配置单镜头时长限制");
        }
        if (llmModelCode == null || llmModelCode.isBlank()) {
            throw new BusinessException(400, "LLM模型编码不能为空");
        }
        if (totalDuration == null || totalDuration <= 0) {
            throw new BusinessException(400, "视频总时长不能为空");
        }

        Long taskId = null;
        int maxShotDuration = videoModel.getVideoDuration();
        if (totalDuration < maxShotDuration) {
            maxShotDuration = totalDuration;
        }
        String aspectRatio = videoModel.getVideoAspectRatio() != null ? videoModel.getVideoAspectRatio() : "9:16";
        boolean productMode = product != null && product.hasContent();

        String userPrompt;
        if (productMode) {
            userPrompt = PRODUCT_SCRIPT_USER
                    .replace("{topic}", topic)
                    .replace("{productName}", product.getName() == null ? "" : product.getName())
                    .replace("{sellingPoints}", product.getSellingPoints() == null ? "" : product.getSellingPoints())
                    .replace("{productDescription}", product.getDescription() == null ? "" : product.getDescription())
                    .replace("{productImageCount}", String.valueOf(product.getImageCount() == null ? 0 : product.getImageCount()))
                    .replace("{totalDuration}", String.valueOf(totalDuration))
                    .replace("{maxShotDuration}", String.valueOf(maxShotDuration))
                    .replace("{aspectRatio}", aspectRatio);
        } else {
            userPrompt = SCRIPT_ANALYSIS_USER
                    .replace("{topic}", topic)
                    .replace("{totalDuration}", String.valueOf(totalDuration))
                    .replace("{maxShotDuration}", String.valueOf(maxShotDuration))
                    .replace("{aspectRatio}", aspectRatio);
        }

        if (userId != null) {
            com.marketing.generator.dto.GenerateRequest taskReq = new com.marketing.generator.dto.GenerateRequest();
            taskReq.setPlatform("AI视频Agent");
            taskReq.setModule("video_agent");
            taskReq.setTaskType("video_agent_script");
            taskReq.setUserPrompt(productMode && product.getName() != null && !product.getName().isBlank()
                    ? topic + "｜商品：" + product.getName() : topic);
            taskReq.setLlmModel(llmModelCode);
            taskReq.setVideoModel(videoModel.getCode());
            taskId = genTaskService.createTask(userId, taskReq);
        }

        try {
            log.info("分镜分析使用LLM模型: code={}, 商品模式={}, 总时长={}s, 单镜最大={}s",
                    llmModelCode, productMode, totalDuration, maxShotDuration);
            String raw = llmDispatchService.chat(llmModelCode,
                    productMode ? PRODUCT_SCRIPT_SYSTEM : SCRIPT_ANALYSIS_SYSTEM, userPrompt);

            String cleanJson = cleanJsonResponse(raw);
            if (cleanJson == null || cleanJson.isEmpty() || !cleanJson.startsWith("{")) {
                log.warn("LLM未返回有效JSON,可能拒绝生成, raw={}", raw);
                if (taskId != null) {
                    genTaskService.markFailed(taskId, "LLM拒绝生成: " + (raw != null && raw.length() > 200 ? raw.substring(0, 200) : raw));
                }
                throw new BusinessException(400, "主题可能涉及违规或敏感内容,LLM拒绝生成分镜脚本,请更换主题后重试");
            }
            JSONObject obj = JSONUtil.parseObj(cleanJson);
            VideoScriptResponse response = parseScriptResponse(obj, videoModel, totalDuration);
            response.setTaskId(taskId);

            // 写入视频参数(所有分镜统一使用)
            VideoScriptResponse.VideoParams videoParams = new VideoScriptResponse.VideoParams();
            videoParams.setQuality(quality != null ? quality : (videoModel.getVideoQualityDefault() != null ? videoModel.getVideoQualityDefault() : "speed"));
            videoParams.setFps(fps != null ? fps : (videoModel.getVideoFpsDefault() != null ? videoModel.getVideoFpsDefault() : 30));
            videoParams.setSize(size != null ? size : (videoModel.getVideoSizeDefault() != null ? videoModel.getVideoSizeDefault() : "1920x1080"));
            videoParams.setWithAudio(withAudio != null ? withAudio : (videoModel.getVideoAudioDefault() != null && videoModel.getVideoAudioDefault() == 1));
            response.setVideoParams(videoParams);

            if (taskId != null) {
                com.marketing.generator.dto.GenerateResult genResult = new com.marketing.generator.dto.GenerateResult();
                genResult.setContent(JSONUtil.toJsonStr(response));
                genTaskService.markSuccess(taskId, genResult);
            }
            return response;
        } catch (BusinessException e) {
            if (taskId != null && e.getCode() != 400) {
                genTaskService.markFailed(taskId, e.getMessage());
            }
            throw e;
        } catch (Exception e) {
            log.error("解析分镜脚本失败", e);
            if (taskId != null) {
                genTaskService.markFailed(taskId, e.getMessage());
            }
            throw new BusinessException(500, "分镜脚本解析失败,请稍后重试");
        }
    }

    /**
     * 视频模型级积分优先，未配置时回退到功能积分 video:agent。
     */
    private int resolveVideoPoints(SysLlmModel videoModel) {
        if (videoModel != null && videoModel.getPointsCost() != null && videoModel.getPointsCost() > 0) {
            return videoModel.getPointsCost();
        }
        int cost = featurePointsService.getCost("video:agent");
        return cost > 0 ? cost : 120;
    }

    private String cleanJsonResponse(String raw) {
        if (raw == null) {
            return null;
        }
        String cleaned = raw.trim();
        if (cleaned.startsWith("```json")) {
            cleaned = cleaned.substring(7);
        } else if (cleaned.startsWith("```")) {
            cleaned = cleaned.substring(3);
        }
        if (cleaned.endsWith("```")) {
            cleaned = cleaned.substring(0, cleaned.length() - 3);
        }
        cleaned = cleaned.trim();
        int firstBrace = cleaned.indexOf('{');
        int lastBrace = cleaned.lastIndexOf('}');
        if (firstBrace < 0 || lastBrace < firstBrace) {
            return cleaned;
        }
        cleaned = cleaned.substring(firstBrace, lastBrace + 1);
        return cleaned.trim();
    }

    private VideoScriptResponse parseScriptResponse(JSONObject obj, SysLlmModel videoModel, int expectedTotalDuration) {
        VideoScriptResponse response = new VideoScriptResponse();
        response.setTitle(obj.getStr("title", "未命名脚本"));
        response.setDescription(obj.getStr("description", ""));
        response.setCharacterSetting(obj.getStr("characterSetting", ""));
        response.setModelId(videoModel.getId());
        response.setModelName(videoModel.getName());
        response.setModelDuration(videoModel.getVideoDuration());

        JSONArray shotsArray = obj.getJSONArray("shots");
        if (shotsArray == null || shotsArray.isEmpty()) {
            throw new BusinessException(500, "分镜脚本为空");
        }

        int maxShotDuration = videoModel.getVideoDuration();
        List<Shot> shots = new ArrayList<>();
        int totalDuration = 0;

        for (int i = 0; i < shotsArray.size(); i++) {
            JSONObject shotObj = shotsArray.getJSONObject(i);
            Shot shot = new Shot();
            shot.setShotId(shotObj.getStr("shotId", "shot_" + String.format("%03d", i + 1)));
            shot.setNumber(shotObj.getInt("number", i + 1));
            int dur = shotObj.getInt("duration", 3);
            if (dur > maxShotDuration) {
                log.warn("分镜{}时长{}s超过模型单镜限制{}s,自动截断", shot.getShotId(), dur, maxShotDuration);
                dur = maxShotDuration;
            }
            if (dur <= 0) {
                dur = 3;
            }
            shot.setDuration(dur);
            shot.setScene(shotObj.getStr("scene", ""));
            shot.setLighting(shotObj.getStr("lighting", ""));
            shot.setCharacters(shotObj.getStr("characters", ""));
            shot.setObjects(shotObj.getStr("objects", ""));
            shot.setProductFocus(shotObj.getBool("productFocus", false));
            shot.setProductDetail(shotObj.getStr("productDetail", ""));
            shot.setBackground(shotObj.getStr("background", ""));
            shot.setAction(shotObj.getStr("action", ""));
            shot.setNarration(shotObj.getStr("narration", ""));
            shot.setSubtitle(shotObj.getStr("subtitle", ""));
            shot.setImagePrompt(shotObj.getStr("imagePrompt", ""));
            shot.setStatus("pending");
            shots.add(shot);
            totalDuration += dur;
        }

        response.setShots(shots);
        response.setTotalDuration(totalDuration);
        // 预估积分按所选视频模型的积分配置，未配置时回退到功能积分 video:agent
        response.setEstimatedPoints(shots.size() * resolveVideoPoints(videoModel));

        log.info("分镜解析完成: {}个镜头, 总时长{}s (期望{}s), 单镜最大{}s",
                shots.size(), totalDuration, expectedTotalDuration, maxShotDuration);
        return response;
    }

    public String generateShotPreviewImage(Long videoModelId, String imageModelCode, String imagePrompt,
                                           String aspectRatio, String referenceImage) {
        SysLlmModel videoModel = sysLlmModelMapper.selectById(videoModelId);
        if (videoModel == null) {
            throw new BusinessException(400, "视频模型不存在");
        }
        if (imageModelCode == null || imageModelCode.isBlank()) {
            throw new BusinessException(400, "图片模型编码不能为空");
        }
        String ar = aspectRatio != null && !aspectRatio.isBlank() ? aspectRatio : videoModel.getVideoAspectRatio();
        if (ar == null || ar.isBlank()) {
            ar = "9:16";
        }

        String resp = imageDispatchService.generateImage(imageModelCode, imagePrompt, ar, referenceImage);
        log.info("生图响应(referenceImage={}): {}", referenceImage != null ? "有" : "无", resp);
        List<String> imageUrls = com.marketing.generator.engine.XiaohongshuImageFlow.extractImageUrls(resp);
        if (imageUrls == null || imageUrls.isEmpty()) {
            String snippet = resp == null ? "null" : (resp.length() > 300 ? resp.substring(0, 300) : resp);
            throw new BusinessException(500, "生图失败: 未返回图片数据, 响应: " + snippet);
        }
        return imageUrls.get(0);
    }

    /**
     * 生图成功后，将预览图URL回写到任务内容(JSON)中对应分镜，便于任务历史查看图片
     */
    public void updateShotPreviewImage(Long taskId, String shotId, String imageUrl) {
        if (taskId == null || shotId == null || shotId.isBlank() || imageUrl == null || imageUrl.isBlank()) {
            return;
        }
        // 查询任务的文本结果(脚本JSON)
        List<GenTaskResult> results = genTaskResultMapper.selectList(new LambdaQueryWrapper<GenTaskResult>()
                .eq(GenTaskResult::getTaskId, taskId)
                .eq(GenTaskResult::getResultType, "text")
                .orderByAsc(GenTaskResult::getId));
        if (results == null || results.isEmpty()) {
            return;
        }
        GenTaskResult textResult = results.get(0);
        String content = textResult.getContent();
        if (content == null || content.isBlank()) {
            return;
        }
        try {
            JSONObject obj = JSONUtil.parseObj(content);
            JSONArray shotsArray = obj.getJSONArray("shots");
            if (shotsArray == null || shotsArray.isEmpty()) {
                return;
            }
            boolean updated = false;
            for (int i = 0; i < shotsArray.size(); i++) {
                JSONObject shotObj = shotsArray.getJSONObject(i);
                String sid = shotObj.getStr("shotId");
                if (shotId.equals(sid)) {
                    shotObj.set("previewImageUrl", imageUrl);
                    updated = true;
                    break;
                }
            }
            if (updated) {
                GenTaskResult update = new GenTaskResult();
                update.setId(textResult.getId());
                update.setContent(obj.toString());
                genTaskResultMapper.updateById(update);
                log.info("分镜预览图已回写到任务内容: taskId={}, shotId={}", taskId, shotId);
            }
        } catch (Exception e) {
            log.warn("回写分镜预览图失败: taskId={}, shotId={}, error={}", taskId, shotId, e.getMessage());
        }
    }

    public String generateShotVideo(Long videoModelId, String shotId, String prompt, Integer duration, String aspectRatio,
                                     String quality, Integer fps, String size, Boolean withAudio) {
        return generateShotVideo(videoModelId, shotId, prompt, duration, aspectRatio, quality, fps, size, withAudio, null);
    }

    /**
     * 生成单镜头视频；firstFrameImage 非空时走图生视频（首帧定妆，保证镜头内连贯）。
     */
    public String generateShotVideo(Long videoModelId, String shotId, String prompt, Integer duration, String aspectRatio,
                                     String quality, Integer fps, String size, Boolean withAudio, String firstFrameImage) {
        SysLlmModel videoModel = sysLlmModelMapper.selectById(videoModelId);
        if (videoModel == null) {
            throw new BusinessException(400, "视频模型不存在");
        }

        String apiModel = videoModel.getModelName();
        if (apiModel == null || apiModel.isBlank()) {
            apiModel = videoModel.getCode();
        }
        String provider = videoModel.getProvider();
        int maxRetries = MAX_RETRY_COUNT;
        Exception lastException = null;

        for (int attempt = 1; attempt <= maxRetries; attempt++) {
            try {
                log.info("视频生成第{}次尝试, shotId={}, model={}, provider={}, 首帧={}",
                        attempt, shotId, apiModel, provider, firstFrameImage != null ? "有" : "无");
                String videoTaskId = submitVideoTask(provider, apiModel, prompt, duration, aspectRatio,
                        quality, fps, size, withAudio, firstFrameImage);
                log.info("视频生成成功, shotId={}, taskId={}", shotId, videoTaskId);
                return videoTaskId;
            } catch (Exception e) {
                log.warn("视频生成第{}次失败, shotId={}, error={}", attempt, shotId, e.getMessage());
                lastException = e;
                if (attempt < maxRetries) {
                    try {
                        Thread.sleep(RETRY_DELAY_MS * attempt);
                    } catch (InterruptedException ie) {
                        Thread.currentThread().interrupt();
                        break;
                    }
                }
            }
        }

        log.error("视频生成全部{}次尝试均失败, shotId={}", maxRetries, shotId);
        throw new BusinessException(500, "视频生成失败: " + (lastException != null ? lastException.getMessage() : "unknown"));
    }

    private String submitVideoTask(String provider, String apiModel, String prompt, Integer duration, String aspectRatio,
                                   String quality, Integer fps, String size, Boolean withAudio, String firstFrameImage) {
        if ("minimax_video".equals(provider)) {
            if (!com.marketing.generator.engine.DouyinVideoService.isMinimaxH3(apiModel)) {
                throw new BusinessException(500, "不支持的 MiniMax 视频模型: " + apiModel + "，请使用 H3 系列模型");
            }
            return submitMinimaxH3Video(apiModel, prompt, duration, aspectRatio, size, firstFrameImage);
        }
        if ("zhipu_video".equals(provider)) {
            return submitCogVideoXVideo(apiModel, prompt, duration, aspectRatio, quality, fps, size, withAudio, firstFrameImage);
        }
        throw new BusinessException(500, "不支持的视频模型 provider: " + provider);
    }

    /**
     * MiniMax-H3 系列（视频生成 V2 接口）：时长归一到 4~15 秒，分辨率走 480P/768P/2K 档位。
     */
    private String submitMinimaxH3Video(String apiModel, String prompt, Integer duration, String aspectRatio,
                                        String size, String firstFrameImage) {
        String resp = minimaxMediaClient.submitVideoV2(apiModel, prompt, duration, aspectRatio, size, firstFrameImage);
        log.info("Minimax H3视频提交响应: {}", resp);

        JSONObject obj = JSONUtil.parseObj(resp);
        JSONObject error = obj.getJSONObject("error");
        if (error != null) {
            String errMsg = error.getStr("message");
            throw new BusinessException(500, "视频任务提交失败: " + (errMsg != null ? errMsg : error.toString()));
        }
        String taskId = obj.getStr("task_id");
        if (taskId == null || taskId.isBlank()) {
            JSONObject task = obj.getJSONObject("task");
            taskId = task != null ? task.getStr("id") : null;
        }
        if (taskId == null || taskId.isBlank()) {
            throw new BusinessException(500, "视频任务提交失败: 未返回task_id, resp=" + truncateResp(resp));
        }
        return taskId;
    }

    private String submitCogVideoXVideo(String apiModel, String prompt, Integer duration, String aspectRatio,
                                         String quality, Integer fps, String size, Boolean withAudio,
                                         String firstFrameImage) {
        String durStr = duration != null && duration > 0 ? String.valueOf(duration) : null;
        String actualSize = (size != null && !size.isBlank()) ? size : mapSizeFromAspectRatio(aspectRatio);
        String resp = cogVideoXClient.submitVideo(apiModel, prompt, firstFrameImage, durStr, actualSize,
                quality, fps, withAudio);
        log.info("CogVideoX视频提交响应: {}", resp);

        JSONObject obj = JSONUtil.parseObj(resp);
        JSONObject errorObj = obj.getJSONObject("error");
        if (errorObj != null) {
            String errMsg = errorObj.getStr("message");
            throw new BusinessException(500, "视频任务提交失败: " + (errMsg != null ? errMsg : errorObj.toString()));
        }
        String taskStatus = obj.getStr("task_status");
        if (isCogFailed(taskStatus)) {
            throw new BusinessException(500, "视频任务提交失败: " + taskStatus);
        }
        String id = obj.getStr("id");
        if (id == null || id.isEmpty()) {
            throw new BusinessException(500, "视频任务提交失败: 未返回任务ID, resp=" + truncateResp(resp));
        }
        return id;
    }

    private String mapSizeFromAspectRatio(String aspectRatio) {
        if (aspectRatio == null || aspectRatio.isBlank()) {
            return null;
        }
        String ar = aspectRatio.trim();
        if ("16:9".equals(ar) || "16/9".equals(ar)) {
            return "1920x1080";
        }
        if ("9:16".equals(ar) || "9/16".equals(ar)) {
            return "1080x1920";
        }
        if ("1:1".equals(ar) || "1/1".equals(ar)) {
            return "1024x1024";
        }
        return null;
    }

    private boolean isCogFailed(String taskStatus) {
        return "FAIL".equalsIgnoreCase(taskStatus) || "FAILED".equalsIgnoreCase(taskStatus);
    }

    private String truncateResp(String resp) {
        if (resp == null) {
            return "";
        }
        return resp.length() > 300 ? resp.substring(0, 300) : resp;
    }

    public Map<String, Object> queryVideoStatus(String provider, String taskId) {
        return queryVideoStatus(provider, taskId, null);
    }

    /**
     * 查询第三方视频生成状态，统一返回 status: processing/success/failed。
     * MiniMax 目前仅支持 H3 系列（V2 查询协议）。
     * 查询接口本身异常时按 processing 处理，避免网络抖动被误判为生成失败。
     */
    public Map<String, Object> queryVideoStatus(String provider, String taskId, String apiModel) {
        Map<String, Object> result = new HashMap<>();
        result.put("taskId", taskId);
        result.put("status", "processing");
        if (taskId == null || taskId.isBlank()) {
            result.put("status", "failed");
            result.put("message", "第三方任务ID为空");
            return result;
        }
        try {
            if ("minimax_video".equals(provider)) {
                if (!com.marketing.generator.engine.DouyinVideoService.isMinimaxH3(apiModel)) {
                    result.put("status", "failed");
                    result.put("message", "不支持的 MiniMax 视频模型: " + apiModel + "，请使用 H3 系列模型");
                    return result;
                }
                return queryMinimaxH3Status(taskId, result);
            }
            if ("zhipu_video".equals(provider)) {
                String resp = cogVideoXClient.queryVideo(taskId);
                JSONObject obj = JSONUtil.parseObj(resp);
                String raw = obj.getStr("task_status", "");
                result.put("rawStatus", raw);
                if ("SUCCESS".equalsIgnoreCase(raw)) {
                    String url = extractCogVideoUrl(obj);
                    result.put("status", url != null && !url.isBlank() ? "success" : "failed");
                    result.put("videoUrl", url);
                    result.put("coverUrl", extractCogCoverUrl(obj));
                    if (url == null || url.isBlank()) {
                        result.put("message", "第三方未返回视频地址");
                    }
                } else if (isCogFailed(raw)) {
                    result.put("status", "failed");
                    result.put("message", obj.getStr("error", "第三方生成失败"));
                }
                return result;
            }
            result.put("status", "failed");
            result.put("message", "不支持的视频provider: " + provider);
            return result;
        } catch (Exception e) {
            log.warn("查询视频状态异常: provider={}, taskId={}, error={}", provider, taskId, e.getMessage());
            result.put("status", "processing");
            result.put("message", e.getMessage());
            return result;
        }
    }

    /**
     * MiniMax-H3 查询解析：V2 响应为 {"task":{"status":"queued|running|succeeded|failed|cancelled","content":{"url":"..."}}}。
     */
    private Map<String, Object> queryMinimaxH3Status(String taskId, Map<String, Object> result) {
        String resp = minimaxMediaClient.queryVideoV2(taskId);
        JSONObject obj = JSONUtil.parseObj(resp);
        JSONObject task = obj.getJSONObject("task");
        JSONObject target = task != null ? task : obj;
        String raw = target.getStr("status", "");
        result.put("rawStatus", raw);
        if ("succeeded".equalsIgnoreCase(raw)) {
            JSONObject content = target.getJSONObject("content");
            String url = content != null ? content.getStr("url") : null;
            result.put("status", url != null && !url.isBlank() ? "success" : "failed");
            result.put("videoUrl", url);
            if (url == null || url.isBlank()) {
                result.put("message", "未获取到视频下载地址");
            }
        } else if ("failed".equalsIgnoreCase(raw) || "cancelled".equalsIgnoreCase(raw)) {
            result.put("status", "failed");
            result.put("message", "第三方生成失败: " + raw);
        }
        return result;
    }

    static String extractCogVideoUrl(JSONObject obj) {
        Object videoResult = obj.get("video_result");
        if (videoResult instanceof JSONArray) {
            JSONArray results = (JSONArray) videoResult;
            if (!results.isEmpty()) {
                JSONObject first = results.getJSONObject(0);
                if (first != null) {
                    String url = first.getStr("url");
                    if (url != null && !url.isBlank()) {
                        return url;
                    }
                }
            }
        } else if (videoResult instanceof JSONObject) {
            String url = ((JSONObject) videoResult).getStr("url");
            if (url != null && !url.isBlank()) {
                return url;
            }
        }
        String direct = obj.getStr("video_url");
        return direct != null && !direct.isBlank() ? direct : null;
    }

    static String extractCogCoverUrl(JSONObject obj) {
        Object videoResult = obj.get("video_result");
        if (videoResult instanceof JSONArray) {
            JSONArray results = (JSONArray) videoResult;
            if (!results.isEmpty()) {
                JSONObject first = results.getJSONObject(0);
                if (first != null) {
                    return first.getStr("cover_image_url");
                }
            }
        } else if (videoResult instanceof JSONObject) {
            return ((JSONObject) videoResult).getStr("cover_image_url");
        }
        return null;
    }
}
