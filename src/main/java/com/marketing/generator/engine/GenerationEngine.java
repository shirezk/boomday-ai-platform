package com.marketing.generator.engine;

import com.marketing.generator.common.BusinessException;
import com.marketing.generator.dto.GenerateRequest;
import com.marketing.generator.dto.GenerateResult;
import com.marketing.generator.dto.ImageGenParams;
import com.marketing.generator.entity.CaseLibrary;
import com.marketing.generator.entity.GenTask;
import com.marketing.generator.integration.HotTopicClient;
import com.marketing.generator.service.BrandService;
import com.marketing.generator.service.CaseService;
import com.marketing.generator.service.LlmDispatchService;
import com.marketing.generator.service.PromptTemplateService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

@Slf4j
@Service
public class GenerationEngine {

    private static final int CASE_TOP_K = 4;

    /**
     * 纯媒体生成平台（无需 LLM 热点分析）
     */
    private static final Set<String> MEDIA_ONLY_PLATFORMS = Set.of("AI图片生成", "AI视频生成");

    private boolean requiresLlm(String platform) {
        return platform != null && !MEDIA_ONLY_PLATFORMS.contains(platform);
    }

    private final HotTopicClient hotTopicClient;
    private final LlmDispatchService llmDispatchService;
    private final CaseService caseService;
    private final PromptTemplateService promptTemplateService;
    private final Map<String, PlatformProcessor> processors;
    private final Map<String, ModuleProcessor> moduleProcessors;
    private final GenerationPlanner generationPlanner;
    private final BrandService brandService;

    public GenerationEngine(HotTopicClient hotTopicClient,
                            LlmDispatchService llmDispatchService,
                            CaseService caseService,
                            PromptTemplateService promptTemplateService,
                            List<PlatformProcessor> processors,
                            List<ModuleProcessor> moduleProcessorList,
                            GenerationPlanner generationPlanner,
                            BrandService brandService) {
        this.hotTopicClient = hotTopicClient;
        this.llmDispatchService = llmDispatchService;
        this.caseService = caseService;
        this.promptTemplateService = promptTemplateService;
        this.generationPlanner = generationPlanner;
        this.brandService = brandService;
        Map<String, PlatformProcessor> map = new HashMap<>();
        if (processors != null) {
            for (PlatformProcessor processor : processors) {
                map.put(processor.platform(), processor);
            }
        }
        this.processors = map;

        Map<String, ModuleProcessor> moduleMap = new HashMap<>();
        if (moduleProcessorList != null) {
            for (ModuleProcessor processor : moduleProcessorList) {
                moduleMap.put(processor.supportedModule(), processor);
            }
        }
        this.moduleProcessors = moduleMap;
    }

    public GenerateResult generate(GenerateRequest req, Long userId) {
        return generate(req, userId, null);
    }

    public GenerateResult generate(GenerateRequest req, Long userId, Long taskId) {
        PlatformProcessor processor = processors.get(req.getPlatform());
        if (processor == null) {
            throw new BusinessException(400, "不支持的平台: " + req.getPlatform());
        }

        GenerateContext ctx = new GenerateContext();
        ctx.setBrand(req.getBrand());
        String brandContext = req.getBrandContext();
        if ((brandContext == null || brandContext.isBlank()) && req.getBrandId() != null) {
            brandContext = brandService.brandContext(req.getBrandId(), userId);
        }
        ctx.setBrandContext(brandContext);
        ctx.setPlatform(req.getPlatform());
        ctx.setChannel(req.getChannel());
        ctx.setTaskType(req.getTaskType());
        ctx.setHotTopic(req.getHotTopic());
        ctx.setVideoModel(req.getVideoModel());
        ctx.setWithImage(Boolean.TRUE.equals(req.getWithImage()));
        ctx.setUserId(userId);
        ctx.setLlmModel(req.getLlmModel());
        ctx.setImageParams(req.getImageParams() != null
                ? req.getImageParams().normalized()
                : ImageGenParams.defaults());
        ctx.setImagePrompt(req.getImagePrompt());
        ctx.setReferenceImage(req.getReferenceImage());
        ctx.setUserPrompt(req.getUserPrompt());
        ctx.setVideoDuration(req.getVideoDuration());
        ctx.setVideoAspectRatio(req.getVideoAspectRatio());
        ctx.setVideoMode(req.getVideoMode());
        ctx.setVideoQuality(req.getVideoQuality());
        ctx.setVideoFps(req.getVideoFps());
        ctx.setVideoSize(req.getVideoSize());
        ctx.setVideoWithAudio(req.getVideoWithAudio());
        ctx.setTaskId(taskId);
        ctx.setCases(Collections.emptyList());

        String hotKey = mapPlatformToHotKey(req.getPlatform());
        String rawHotJson = "";
        try {
            rawHotJson = hotTopicClient.fetchHot(hotKey);
        } catch (Exception e) {
            // 热点接口失败不阻断内容生成，降级为不注入实时热点
            log.warn("拉取实时热点失败, 平台={}: {}", req.getPlatform(), e.getMessage());
        }
        String formattedHot = HotFormatter.format(rawHotJson, req.getPlatform());
        ctx.setFormattedHot(formattedHot);

        if (requiresLlm(req.getPlatform())) {
            String fallback = promptTemplateService.getFallbackByPlatform("热点洞察");
            String hotSkill = promptTemplateService.getSkillByPlatform("热点洞察");
            String systemPrompt = joinNonBlank("\n\n", fallback, hotSkill, HotAnalysisPrompts.SYSTEM_PROMPT);
            String userPrompt = HotAnalysisPrompts.buildUserPrompt(
                    req.getBrand(), req.getHotTopic(), formattedHot);
            String hotAnalysis = llmDispatchService.chat(req.getLlmModel(), systemPrompt, userPrompt);
            ctx.setHotAnalysis(hotAnalysis);
        }

        if (shouldSearchCases(req.getPlatform())) {
            List<CaseLibrary> cases = caseService.search(req.getPlatform(), req.getHotTopic(), CASE_TOP_K);
            ctx.setCases(cases != null ? cases : Collections.emptyList());
        }

        GenerateResult result = processor.process(ctx);
        if (result != null) {
            String sys = ctx.getFullSystemPrompt();
            String usr = ctx.getFullUserPrompt();
            if (sys != null || usr != null) {
                StringBuilder sb = new StringBuilder();
                if (sys != null && !sys.isBlank()) {
                    sb.append("【System Prompt】\n").append(sys);
                }
                if (usr != null && !usr.isBlank()) {
                    if (sb.length() > 0) sb.append("\n\n");
                    sb.append("【User Prompt】\n").append(usr);
                }
                result.setFullPrompt(sb.toString());
            }
        }
        return result;
    }

    /**
     * 根据模块和任务类型返回对应的模块处理器
     *
     * @param module   模块标识: marketing / chatbot 等
     * @param taskType 任务类型
     * @return 匹配的 ModuleProcessor, 未匹配返回 null
     */
    public ModuleProcessor getProcessor(String module, String taskType) {
        if (module == null) {
            module = "marketing";
        }
        ModuleProcessor processor = moduleProcessors.get(module);
        if (processor == null) {
            return null;
        }
        if (taskType != null && !processor.supportsTaskType(taskType)) {
            return null;
        }
        return processor;
    }

    /**
     * 路由并处理任务, 根据 GenTask 的 module 字段决定处理流程
     */
    public void routeAndProcess(GenTask task) {
        String module = task.getModule() != null ? task.getModule() : "marketing";
        ModuleProcessor processor = getProcessor(module, task.getTaskType());
        if (processor == null) {
            throw new BusinessException(400, "不支持的模块或任务类型: " + module + "/" + task.getTaskType());
        }
        processor.process(task);
    }

    /**
     * 可选规划模式: 根据 context 与目标平台构建 GenerationPlan 并按依赖顺序逐步执行,
     * 全部步骤完成后返回最终计划(含每步 output)。
     *
     * @param context         生成上下文(需已填充 userPrompt / brand / hotTopic 等)
     * @param targetPlatforms 目标平台代码列表
     * @return 已执行完毕的 GenerationPlan
     */
    public GenerationPlan generateWithPlan(GenerateContext context, List<String> targetPlatforms) {
        if (context == null) {
            throw new BusinessException(400, "GenerateContext 不能为空");
        }
        GenerationPlan plan = generationPlanner.plan(
                context.getUserPrompt(), targetPlatforms, inferContentType(context));

        int safetyGuard = plan.getSteps().size() * 4 + 8;
        int iter = 0;
        while (!plan.isCompleted() && iter < safetyGuard) {
            GenerationStep next = plan.nextExecutableStep();
            if (next == null) {
                break;
            }
            int idx = plan.getSteps().indexOf(next);
            executeStep(plan, idx, context);
            iter++;
        }
        return plan;
    }

    /**
     * 执行计划中的单个步骤。验证依赖完成后, 按步骤类型分派:
     * 文本类(title/body/tags/description/script)调用 LLM 生成;
     * 图片/视频类在当前 scope 内标记为待外部处理器消费, 仅记录占位输出。
     *
     * @param plan      生成计划
     * @param stepIndex 步骤索引
     * @param context   生成上下文
     */
    public void executeStep(GenerationPlan plan, int stepIndex, GenerateContext context) {
        if (plan == null || stepIndex < 0 || stepIndex >= plan.getSteps().size()) {
            throw new BusinessException(400, "无效的步骤索引: " + stepIndex);
        }
        GenerationStep step = plan.getSteps().get(stepIndex);
        if (step.isCompleted()) {
            return;
        }
        for (Integer dep : step.getDependencies()) {
            if (dep == null || dep < 0 || dep >= plan.getSteps().size() || !plan.getSteps().get(dep).isCompleted()) {
                throw new BusinessException(400, "步骤 [" + step.getTitle() + "] 依赖未满足: " + dep);
            }
        }

        String output;
        switch (step.getType()) {
            case GENERATE_TITLE:
                output = callLlm(context, "你是一名营销标题写手, 请为以下内容生成 1 个吸睛标题, 不超过平台长度限制。",
                        composeUserPrompt(context, "标题"));
                break;
            case GENERATE_BODY:
                output = callLlm(context, "你是一名营销文案写手, 请基于上下文生成正文, 风格契合目标平台。",
                        composeUserPrompt(context, "正文"));
                break;
            case GENERATE_TAGS:
                output = callLlm(context, "请基于上下文生成 5-10 个营销标签, 用逗号分隔。",
                        composeUserPrompt(context, "标签"));
                break;
            case GENERATE_DESCRIPTION:
                output = callLlm(context, "请为视频生成简短描述, 突出卖点与封面信息。",
                        composeUserPrompt(context, "视频描述"));
                break;
            case GENERATE_SCRIPT:
                output = callLlm(context, "请生成 60-90 秒短视频脚本, 包含分镜与口播文案。",
                        composeUserPrompt(context, "视频脚本"));
                break;
            case GENERATE_IMAGE:
                output = "[pending image generation] platform=" + context.getPlatform()
                        + ", params=" + context.getImageParams();
                break;
            case GENERATE_VIDEO:
                output = "[pending video generation] model=" + context.getVideoModel()
                        + ", prompt=" + context.getUserPrompt();
                break;
            default:
                output = "[unsupported step type]";
                break;
        }
        step.setOutput(output);
        step.setCompleted(true);
    }

    private String inferContentType(GenerateContext context) {
        if (context == null) {
            return "text";
        }
        boolean withImage = Boolean.TRUE.equals(context.getWithImage());
        boolean hasVideo = context.getVideoModel() != null && !context.getVideoModel().isBlank();
        if (withImage && hasVideo) {
            return "mixed";
        }
        if (hasVideo) {
            return "video";
        }
        if (withImage) {
            return "image";
        }
        return "text";
    }

    private String composeUserPrompt(GenerateContext context, String taskLabel) {
        StringBuilder sb = new StringBuilder();
        sb.append("任务: ").append(taskLabel).append('\n');
        if (context.getBrand() != null) {
            sb.append("品牌: ").append(context.getBrand()).append('\n');
        }
        if (context.getHotTopic() != null) {
            sb.append("热点: ").append(context.getHotTopic()).append('\n');
        }
        if (context.getHotAnalysis() != null) {
            sb.append("热点分析:\n").append(context.getHotAnalysis()).append('\n');
        }
        if (context.getUserPrompt() != null) {
            sb.append("用户输入: ").append(context.getUserPrompt()).append('\n');
        }
        return sb.toString();
    }

    private String callLlm(GenerateContext context, String systemPrompt, String userPrompt) {
        try {
            return llmDispatchService.chat(context.getLlmModel(), systemPrompt, userPrompt);
        } catch (Exception ex) {
            return "[llm error] " + ex.getMessage();
        }
    }

    private boolean shouldSearchCases(String platform) {
        return "小红书".equals(platform) || "公众号".equals(platform) || "微信公众号".equals(platform)
                || "微博".equals(platform);
    }

    private String mapPlatformToHotKey(String platform) {
        if (platform == null) {
            return "weibo";
        }
        return switch (platform) {
            case "小红书" -> "rednote";
            case "抖音" -> "douyin";
            case "B站" -> "bili";
            case "微博", "公众号", "微信公众号" -> "weibo";
            case "知乎" -> "zhihu";
            default -> "weibo";
        };
    }

    private String joinNonNull(String delimiter, String... parts) {
        StringBuilder sb = new StringBuilder();
        for (String part : parts) {
            if (part == null || part.isEmpty()) {
                continue;
            }
            if (!sb.isEmpty()) {
                sb.append(delimiter);
            }
            sb.append(part);
        }
        return sb.toString();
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
