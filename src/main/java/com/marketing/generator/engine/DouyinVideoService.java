package com.marketing.generator.engine;

import cn.hutool.json.JSONArray;
import cn.hutool.json.JSONObject;
import cn.hutool.json.JSONUtil;
import com.marketing.generator.common.BusinessException;
import com.marketing.generator.dto.DouyinScript;
import com.marketing.generator.entity.GenTask;
import com.marketing.generator.entity.GenTaskResult;
import com.marketing.generator.integration.CogVideoXClient;
import com.marketing.generator.service.LlmDispatchService;
import com.marketing.generator.integration.MinimaxMediaClient;
import com.marketing.generator.mapper.GenTaskMapper;
import com.marketing.generator.mapper.GenTaskResultMapper;
import com.marketing.generator.service.PromptTemplateService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.Map;

@Service
public class DouyinVideoService {

    private static final Logger log = LoggerFactory.getLogger(DouyinVideoService.class);

    public static final String MODEL_MINIMAX_H3_PREFIX = "MiniMax-H3";
    public static final String MODEL_COGVIDEO = "CogVideoX-3";

    public static final String DOUYIN_VIDEO_SCRIPT_SYSTEM =
            "你是抖音短视频脚本编剧，擅长结合热点与品牌卖点产出强钩子、有节奏的短视频脚本。\n" +
            "输出要求：仅输出一个JSON对象，禁止输出解释文字、禁止输出代码块标记。\n" +
            "JSON字段：\n" +
            "- title：脚本标题（字符串，15字以内）\n" +
            "- script_content：脚本正文，Markdown格式，包含分镜（镜头/画面/口播/字幕）与BGM建议（字符串）\n" +
            "- video_prompt_en：用于AI视频生成的英文提示词，描述画面主体、风格、镜头运动、光影、画质（字符串）\n" +
            "- tags：话题标签数组（字符串数组，3-5个）";

    public static final String DOUYIN_VIDEO_SCRIPT_USER =
            "品牌/产品：{brand}\n" +
            "用户指定热点：{hot_topic}\n" +
            "实时热点榜：\n{formatted_hot}\n" +
            "热点营销洞察：\n{hot_analysis}\n" +
            "参考案例：\n{cases}\n\n" +
            "请按 system 要求，为品牌「{brand}」生成一个抖音短视频脚本，并输出英文视频生成提示词。";

    /**
     * 纯脚本页使用：直接产出可展示、可拍摄的 Markdown 分镜脚本，避免自由文本没有分镜。
     */
    public static final String SCRIPT_MARKDOWN_SYSTEM =
            "你是抖音短视频脚本编剧。只输出 Markdown 脚本正文，禁止输出 JSON、代码块标记或额外解释。\n" +
            "必须严格包含以下结构（标题层级与表格列名保持一致）：\n" +
            "## 脚本标题\n" +
            "给出 1 个有吸引力的标题。\n" +
            "## 基本信息\n" +
            "- 平台：抖音\n" +
            "- 总时长：按用户要求填写\n" +
            "- 风格：按用户要求填写\n" +
            "- BGM：给出风格、情绪与卡点建议，并提示使用平台热门音乐库、注意商用版权\n" +
            "## 热点结合\n" +
            "用 1-2 句话说明选择的热点、与品牌的结合方式；若不适合结合热点，说明原因。\n" +
            "## 分镜脚本\n" +
            "必须输出 Markdown 表格，表头固定为：\n" +
            "| 分镜 | 时间 | 画面描述 | 口播文案 | 字幕 |\n" +
            "| --- | --- | --- | --- | --- |\n" +
            "表格至少 5 行、最多 8 行，时间连续覆盖完整视频；画面描述要具体到景别、构图、动作、画面元素，能直接拍摄或生成画面；口播口语化、有节奏；字幕简短突出关键词。\n" +
            "叙事节奏：3 秒钩子 → 痛点/冲突 → 主题或产品展开 → 情绪反转/惊喜 → 行动号召。\n" +
            "## 话题标签\n" +
            "输出 3-5 个话题标签，用空格分隔。\n" +
            "除上述内容外不要添加其他章节。";

    private final MinimaxMediaClient minimaxMediaClient;
    private final CogVideoXClient cogVideoXClient;
    private final LlmDispatchService llmDispatchService;
    private final GenTaskMapper genTaskMapper;
    private final GenTaskResultMapper genTaskResultMapper;
    private final PromptTemplateService promptTemplateService;

    public DouyinVideoService(MinimaxMediaClient minimaxMediaClient,
                              CogVideoXClient cogVideoXClient,
                              LlmDispatchService llmDispatchService,
                              GenTaskMapper genTaskMapper,
                              GenTaskResultMapper genTaskResultMapper,
                              PromptTemplateService promptTemplateService) {
        this.minimaxMediaClient = minimaxMediaClient;
        this.cogVideoXClient = cogVideoXClient;
        this.llmDispatchService = llmDispatchService;
        this.genTaskMapper = genTaskMapper;
        this.genTaskResultMapper = genTaskResultMapper;
        this.promptTemplateService = promptTemplateService;
    }

    public DouyinScript generateScript(GenerateContext ctx) {
        Map<String, String> vars = PromptTemplates.buildVars(ctx);
        String fallback = promptTemplateService.getFallbackByPlatform("视频脚本");
        String skill = promptTemplateService.getSkillByPlatform("视频脚本");
        String system = joinNonBlank("\n\n", fallback, skill);
        String user = PromptRenderer.render(DOUYIN_VIDEO_SCRIPT_USER, vars);
        if (ctx.getUserPrompt() != null && !ctx.getUserPrompt().isBlank()) {
            user = user + "\n\n【用户补充指令】\n" + ctx.getUserPrompt().trim();
        }
        String raw = llmDispatchService.chat(ctx.getLlmModel(), system, user);
        return VideoScriptParser.parse(raw);
    }

    /**
     * 仅生成 Markdown 分镜脚本（不创建视频任务），供「视频脚本」页面使用。
     */
    public String generateScriptMarkdown(GenerateContext ctx) {
        StringBuilder user = new StringBuilder();
        user.append("平台：").append(ctx.getPlatform() == null ? "抖音" : ctx.getPlatform()).append('\n');
        user.append("品牌/主题：").append(ctx.getBrand() == null ? "" : ctx.getBrand()).append('\n');
        if (ctx.getUserPrompt() != null && !ctx.getUserPrompt().isBlank()) {
            user.append("用户要求：").append(ctx.getUserPrompt().trim()).append('\n');
        }
        if (ctx.getHotTopic() != null && !ctx.getHotTopic().isBlank()) {
            user.append("用户指定热点：").append(ctx.getHotTopic()).append('\n');
        }
        if (ctx.getFormattedHot() != null && !ctx.getFormattedHot().isBlank()) {
            user.append("实时热点榜：\n").append(ctx.getFormattedHot()).append('\n');
        }
        if (ctx.getHotAnalysis() != null && !ctx.getHotAnalysis().isBlank()) {
            user.append("热点营销洞察：\n").append(ctx.getHotAnalysis()).append('\n');
        }
        user.append("请严格按系统要求输出完整的分镜脚本，分镜表至少 5 行。");
        return llmDispatchService.chat(ctx.getLlmModel(), SCRIPT_MARKDOWN_SYSTEM, user.toString());
    }

    public String submitVideoTask(String videoModel, String prompt) {
        return submitVideoTask(videoModel, prompt, null, null, null, null);
    }

    public String submitVideoTask(String videoModel, String prompt, String duration, String aspectRatio) {
        return submitVideoTask(videoModel, prompt, duration, aspectRatio, null, null);
    }

    public String submitVideoTask(String videoModel, String prompt, String duration, String aspectRatio,
                                  String videoMode, String referenceImage) {
        return submitVideoTask(videoModel, prompt, duration, aspectRatio, videoMode, referenceImage,
                null, null, null, null);
    }

    /**
     * 全参数视频任务提交，支持画质/帧率/分辨率/音效
     */
    public String submitVideoTask(String videoModel, String prompt, String duration, String aspectRatio,
                                  String videoMode, String referenceImage,
                                  String quality, Integer fps, String size, Boolean withAudio) {
        if (isMinimaxH3(videoModel)) {
            // H3 系列走视频生成 V2 接口：content 多模态数组 + 分辨率档位（480P/768P/2K）
            int dur = parseDuration(duration);
            String resp = minimaxMediaClient.submitVideoV2(videoModel, prompt, dur, aspectRatio, size, referenceImage);
            log.info("MiniMax H3视频提交响应: {}", resp);
            JSONObject obj = JSONUtil.parseObj(resp);
            JSONObject error = obj.getJSONObject("error");
            if (error != null) {
                String apiMsg = error.getStr("message");
                throw new BusinessException(500, "视频任务提交失败: " + (apiMsg != null ? apiMsg : error.toString()));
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
        if (MODEL_COGVIDEO.equals(videoModel)) {
            String apiModel = videoModel.toLowerCase();
            // 优先使用用户选择的size，否则从aspectRatio映射
            String actualSize = (size != null && !size.isBlank()) ? size : mapSizeFromAspectRatio(aspectRatio);
            String resp = cogVideoXClient.submitVideo(apiModel, prompt, referenceImage, duration, actualSize,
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
        throw new BusinessException(501, "不支持的视频模型: " + videoModel);
    }

    private int parseDuration(String duration) {
        if (duration == null || duration.isBlank()) {
            return 6;
        }
        try {
            int d = Integer.parseInt(duration.trim());
            if (d <= 0) {
                return 6;
            }
            return d;
        } catch (NumberFormatException e) {
            return 6;
        }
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

    private String truncateResp(String resp) {
        if (resp == null) {
            return "";
        }
        return resp.length() > 300 ? resp.substring(0, 300) : resp;
    }

    @Async("videoTaskExecutor")
    public void runVideoGenerationAsync(Long taskId, GenerateContext ctx) {
        long start = System.currentTimeMillis();
        try {
            DouyinScript script = generateScript(ctx);
            String videoTaskId = submitVideoTask(ctx.getVideoModel(), script.getVideoPrompt(),
                    ctx.getVideoDuration(), ctx.getVideoAspectRatio(),
                    ctx.getVideoMode(), ctx.getReferenceImage());

            GenTask update = new GenTask();
            update.setId(taskId);
            update.setThirdPartyTaskId(videoTaskId);
            update.setStatus("RUNNING");
            genTaskMapper.updateById(update);

            GenTaskResult result = new GenTaskResult();
            result.setTaskId(taskId);
            result.setResultType("video");
            result.setContent(VideoScriptParser.toMarkdown(script));
            genTaskResultMapper.insert(result);

            log.info("视频任务已提交, taskId={}, thirdPartyTaskId={}, model={}", taskId, videoTaskId, ctx.getVideoModel());
        } catch (Exception e) {
            log.error("视频任务提交失败, taskId={}", taskId, e);
            GenTask update = new GenTask();
            update.setId(taskId);
            update.setStatus("FAILED");
            update.setErrorMsg(e.getMessage());
            update.setDurationMs(System.currentTimeMillis() - start);
            update.setFinishTime(LocalDateTime.now());
            genTaskMapper.updateById(update);
        }
    }

    /**
     * 直接用用户输入的提示词提交视频任务（不走LLM脚本生成，用于 AI视频生成 页面）
     */
    @Async("videoTaskExecutor")
    public void runDirectVideoGenerationAsync(Long taskId, GenerateContext ctx) {
        long start = System.currentTimeMillis();
        try {
            String prompt = ctx.getUserPrompt();
            if (prompt == null || prompt.isBlank()) {
                prompt = ctx.getBrand();
            }
            String videoTaskId = submitVideoTask(ctx.getVideoModel(), prompt,
                    ctx.getVideoDuration(), ctx.getVideoAspectRatio(),
                    ctx.getVideoMode(), ctx.getReferenceImage(),
                    ctx.getVideoQuality(), ctx.getVideoFps(),
                    ctx.getVideoSize(), ctx.getVideoWithAudio());

            GenTask update = new GenTask();
            update.setId(taskId);
            update.setThirdPartyTaskId(videoTaskId);
            update.setStatus("RUNNING");
            genTaskMapper.updateById(update);

            GenTaskResult result = new GenTaskResult();
            result.setTaskId(taskId);
            result.setResultType("video");
            result.setContent("视频生成中，提示词: " + prompt);
            genTaskResultMapper.insert(result);

            log.info("AI视频生成任务已提交, taskId={}, thirdPartyTaskId={}, model={}",
                    taskId, videoTaskId, ctx.getVideoModel());
        } catch (Exception e) {
            log.error("AI视频生成任务提交失败, taskId={}", taskId, e);
            GenTask update = new GenTask();
            update.setId(taskId);
            update.setStatus("FAILED");
            update.setErrorMsg(e.getMessage());
            update.setDurationMs(System.currentTimeMillis() - start);
            update.setFinishTime(LocalDateTime.now());
            genTaskMapper.updateById(update);
        }
    }

    public VideoQueryResult queryVideoStatusOnce(GenTask task) {
        String videoModel = task.getVideoModel();
        String thirdPartyTaskId = task.getThirdPartyTaskId();
        if (isMinimaxH3(videoModel)) {
            return queryMinimaxH3Once(thirdPartyTaskId);
        }
        if (MODEL_COGVIDEO.equals(videoModel)) {
            return queryCogVideoOnce(thirdPartyTaskId);
        }
        return VideoQueryResult.failed("不支持的视频模型: " + videoModel);
    }

    /**
     * H3 系列模型判定：兼容 modelName（MiniMax-H3-Lite）与管理后台配置的 code（minimax-h3-lite）。
     */
    public static boolean isMinimaxH3(String videoModel) {
        return videoModel != null
                && videoModel.toLowerCase(java.util.Locale.ROOT).contains(MODEL_MINIMAX_H3_PREFIX.toLowerCase(java.util.Locale.ROOT));
    }

    private VideoQueryResult queryMinimaxH3Once(String taskId) {
        try {
            String resp = minimaxMediaClient.queryVideoV2(taskId);
            log.info("MiniMax H3视频查询响应, taskId={}, resp={}", taskId, resp);
            JSONObject obj = JSONUtil.parseObj(resp);
            JSONObject task = obj.getJSONObject("task");
            if (task == null) {
                JSONObject error = obj.getJSONObject("error");
                if (error != null) {
                    return VideoQueryResult.failed("视频生成失败: " + error.getStr("message", error.toString()));
                }
                return VideoQueryResult.pending();
            }
            String status = task.getStr("status", "");
            if ("succeeded".equalsIgnoreCase(status)) {
                JSONObject content = task.getJSONObject("content");
                String url = content != null ? content.getStr("url") : null;
                if (url == null || url.isBlank()) {
                    return VideoQueryResult.failed("视频生成成功但未返回下载地址");
                }
                return VideoQueryResult.success(url, null);
            }
            if ("failed".equalsIgnoreCase(status) || "cancelled".equalsIgnoreCase(status)) {
                return VideoQueryResult.failed("视频生成失败: " + status);
            }
            return VideoQueryResult.pending();
        } catch (Exception e) {
            log.error("查询MiniMax H3视频状态异常, taskId={}", taskId, e);
            return VideoQueryResult.failed(e.getMessage());
        }
    }

    private VideoQueryResult queryCogVideoOnce(String taskId) {
        try {
            String resp = cogVideoXClient.queryVideo(taskId);
            log.info("CogVideoX视频查询响应, taskId={}, resp={}", taskId, resp);
            JSONObject obj = JSONUtil.parseObj(resp);
            String taskStatus = obj.getStr("task_status");
            JSONArray videoResult = obj.getJSONArray("video_result");
            boolean hasVideo = videoResult != null && !videoResult.isEmpty();
            if ("SUCCESS".equalsIgnoreCase(taskStatus) || hasVideo) {
                if (!hasVideo) {
                    return VideoQueryResult.failed("视频生成成功但未返回结果");
                }
                JSONObject first = videoResult.getJSONObject(0);
                String url = first.getStr("url");
                String coverUrl = first.getStr("cover_image_url");
                if (url == null || url.isEmpty()) {
                    return VideoQueryResult.failed("视频地址为空");
                }
                return VideoQueryResult.success(url, coverUrl);
            }
            if (isCogFailed(taskStatus)) {
                return VideoQueryResult.failed("视频生成失败: " + taskStatus);
            }
            return VideoQueryResult.pending();
        } catch (Exception e) {
            log.error("查询CogVideoX视频状态异常, taskId={}", taskId, e);
            return VideoQueryResult.failed(e.getMessage());
        }
    }

    private boolean isCogFailed(String taskStatus) {
        if (taskStatus == null) {
            return false;
        }
        return "FAIL".equalsIgnoreCase(taskStatus) || "FAILED".equalsIgnoreCase(taskStatus);
    }

    private String joinNonBlank(String delimiter, String... parts) {
        StringBuilder sb = new StringBuilder();
        for (String part : parts) {
            if (part == null || part.isBlank()) {
                continue;
            }
            if (!sb.isEmpty()) {
                sb.append(delimiter);
            }
            sb.append(part);
        }
        return sb.toString();
    }
}
