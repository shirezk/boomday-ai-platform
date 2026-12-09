package com.marketing.generator.controller.user;

import cn.hutool.json.JSONArray;
import cn.hutool.json.JSONObject;
import cn.hutool.json.JSONUtil;
import com.marketing.generator.common.BusinessException;
import com.marketing.generator.common.Result;
import com.marketing.generator.common.SecurityUtil;
import com.marketing.generator.dto.GenerateResult;
import com.marketing.generator.dto.PrdGenerateRequest;
import com.marketing.generator.dto.PrdResultVO;
import com.marketing.generator.engine.PromptPolicy;
import com.marketing.generator.integration.DeepSeekClient;
import com.marketing.generator.service.FeaturePointsService;
import com.marketing.generator.service.GenTaskService;
import com.marketing.generator.service.MembershipBenefitService;
import com.marketing.generator.service.PointsService;
import com.marketing.generator.service.TaskRefundService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.extern.slf4j.Slf4j;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.ArrayList;
import java.util.List;

@Slf4j
@Tag(name = "PRD生成器")
@SecurityRequirement(name = "Bearer JWT")
@RestController
@RequestMapping("/api/prd")
public class PrdController {

    private static final String MODULE = "prd";

    private final DeepSeekClient deepSeekClient;
    private final PointsService pointsService;
    private final FeaturePointsService featurePointsService;
    private final GenTaskService genTaskService;
    private final MembershipBenefitService membershipBenefitService;
    private final TaskRefundService taskRefundService;

    public PrdController(DeepSeekClient deepSeekClient, PointsService pointsService,
                         FeaturePointsService featurePointsService,
                         GenTaskService genTaskService,
                         MembershipBenefitService membershipBenefitService,
                         TaskRefundService taskRefundService) {
        this.deepSeekClient = deepSeekClient;
        this.pointsService = pointsService;
        this.featurePointsService = featurePointsService;
        this.genTaskService = genTaskService;
        this.membershipBenefitService = membershipBenefitService;
        this.taskRefundService = taskRefundService;
    }

    @Operation(summary = "生成PRD文档", description = "根据产品想法生成结构化的需求文档和产品设计方案")
    @PostMapping("/generate")
    public Result<PrdResultVO> generate(@RequestBody PrdGenerateRequest req) {
        Long userId = requireUserId();
        if (req.getIdea() == null || req.getIdea().isBlank()) {
            throw new BusinessException(400, "idea不能为空");
        }

        String featureCode = "prd_generate";
        // 付费功能统一校验会员权益，避免只扣积分不校验权限
        membershipBenefitService.requireFeature(userId, featureCode);
        Long taskId = genTaskService.createTask(userId, "prd", "prd_generate", featureCode, "生成PRD文档");

        String system = "你是一位资深产品经理，擅长编写可直接评审的 PRD。\n" +
                "输出一个结构化 JSON，不要输出长篇 Markdown 正文，避免单次输出被截断。\n" +
                "要求：\n" +
                "1. 用户故事 5-10 个；acceptanceCriteria 必须使用 Given/When/Then 格式。\n" +
                "2. 功能模块 3-8 个，每个模块 features 3-6 条；每条字符串不超过 200 字。\n" +
                "3. goals 必须可量化；nonFunctionalRequirements 覆盖性能、权限、合规、埋点。\n" +
                "4. outOfScope 明确本期不做的范围；analytics 给出埋点事件与指标；launchPlan 给出上线与灰度步骤。\n" +
                "5. 验收标准覆盖主流程、异常与权限场景。\n" +
                PromptPolicy.JSON_ONLY + "\n" +
                "{\n" +
                "  \"title\": \"产品名称\",\n" +
                "  \"requirementAnalysis\": \"需求分析与拆解\",\n" +
                "  \"goals\": [\"可量化目标1\"],\n" +
                "  \"userStories\": [\n" +
                "    {\"id\": \"US001\", \"title\": \"用户故事标题\", \"description\": \"作为…我希望…以便…\", \"priority\": \"P0|P1|P2\", \"acceptanceCriteria\": \"Given … When … Then …\"}\n" +
                "  ],\n" +
                "  \"modules\": [\n" +
                "    {\"name\": \"模块名称\", \"description\": \"模块描述\", \"features\": [\"功能1\"]}\n" +
                "  ],\n" +
                "  \"coreFlow\": \"核心流程描述\",\n" +
                "  \"nonFunctionalRequirements\": [\"性能/权限/合规/埋点要求\"],\n" +
                "  \"outOfScope\": [\"本期不做\"],\n" +
                "  \"analytics\": [\"埋点事件与指标\"],\n" +
                "  \"launchPlan\": [\"上线与灰度步骤\"],\n" +
                "  \"acceptanceCriteria\": \"总体验收标准\"\n" +
                "}";

        StringBuilder user = new StringBuilder();
        user.append("产品想法：").append(req.getIdea()).append("\n");
        if (req.getProductType() != null && !req.getProductType().isBlank()) {
            user.append("产品类型：").append(req.getProductType()).append("\n");
        }
        if (req.getTargetUser() != null && !req.getTargetUser().isBlank()) {
            user.append("目标用户：").append(req.getTargetUser()).append("\n");
        }
        if (req.getCoreFeatures() != null && !req.getCoreFeatures().isBlank()) {
            user.append("核心功能：").append(req.getCoreFeatures()).append("\n");
        }

        PrdResultVO prd;
        try {
            int cost = featurePointsService.getCost(featureCode);
            pointsService.deduct(userId, cost, taskId, DeepSeekClient.MODEL_PRO,
                    "生成PRD: " + truncate(req.getIdea(), 50), MODULE);
            String content = chatPrdOrThrow(system, user.toString(), "生成PRD文档");
            if (!hasText(content)) {
                throw new BusinessException(500, "PRD生成结果为空，请稍后重试");
            }
            prd = parsePrdResult(content);
            String markdown = toMarkdown(prd);
            if (!hasText(markdown)) {
                throw new BusinessException(500, "PRD生成结果为空，请稍后重试");
            }
            // 将产出写入 gen_task_result，任务历史才能看到完整文档
            genTaskService.markSuccess(taskId, buildTextResult(markdown));
        } catch (RuntimeException e) {
            markFailedQuietly(taskId, e);
            refundQuietly(taskId, userId, "生成PRD文档失败");
            throw e;
        }
        return Result.success(prd);
    }

    @Operation(summary = "生成用户故事", description = "根据需求描述生成用户故事列表")
    @PostMapping("/user-stories")
    public Result<List<PrdResultVO.UserStory>> generateUserStories(@RequestBody PrdGenerateRequest req) {
        Long userId = requireUserId();
        if (req.getIdea() == null || req.getIdea().isBlank()) {
            throw new BusinessException(400, "idea不能为空");
        }

        String featureCode = "prd_user_stories";
        // 付费功能统一校验会员权益
        membershipBenefitService.requireFeature(userId, featureCode);
        Long taskId = genTaskService.createTask(userId, "prd", "prd_user_stories", featureCode, "生成用户故事");

        String system = "你是一位敏捷开发专家。请根据需求描述生成用户故事列表。\n" +
                "要求：5-10 个用户故事；每个包含 id、title、description（作为…我希望…以便…）、"
                + "priority（P0/P1/P2）与 acceptanceCriteria（Given/When/Then 格式）。\n" +
                PromptPolicy.JSON_ONLY + "\n" +
                "[\n" +
                "  {\"id\": \"US001\", \"title\": \"用户故事标题\", \"description\": \"作为…我希望…以便…\", \"priority\": \"P0\", \"acceptanceCriteria\": \"Given … When … Then …\"}\n" +
                "]";

        String user = "需求描述：" + req.getIdea();
        List<PrdResultVO.UserStory> stories = new ArrayList<>();
        try {
            int cost = featurePointsService.getCost(featureCode);
            pointsService.deduct(userId, cost, taskId, DeepSeekClient.MODEL_PRO,
                    "生成用户故事: " + truncate(req.getIdea(), 50), MODULE);
            String content = chatOrThrow(system, user, "生成用户故事", true);
            if (!hasText(content)) {
                throw new BusinessException(500, "用户故事生成结果为空，请稍后重试");
            }
            try {
                JSONArray array = JSONUtil.parseArray(stripCodeFence(content));
                for (Object obj : array) {
                    JSONObject item = JSONUtil.parseObj(obj);
                    stories.add(PrdResultVO.UserStory.builder()
                            .id(item.getStr("id"))
                            .title(item.getStr("title"))
                            .description(item.getStr("description"))
                            .priority(item.getStr("priority"))
                            .acceptanceCriteria(item.getStr("acceptanceCriteria"))
                            .build());
                }
            } catch (Exception e) {
                log.warn("解析用户故事失败: {}", e.getMessage());
            }
            // 解析失败时保留原始文本，避免任务历史没有任何产出
            String markdown = stories.isEmpty() ? content : storiesToMarkdown(stories);
            genTaskService.markSuccess(taskId, buildTextResult(markdown));
        } catch (RuntimeException e) {
            markFailedQuietly(taskId, e);
            refundQuietly(taskId, userId, "生成用户故事失败");
            throw e;
        }
        return Result.success(stories);
    }

    private PrdResultVO parsePrdResult(String content) {
        try {
            JSONObject json = JSONUtil.parseObj(stripCodeFence(content));

            List<PrdResultVO.UserStory> userStories = new ArrayList<>();
            JSONArray storiesArray = json.getJSONArray("userStories");
            if (storiesArray != null) {
                for (Object obj : storiesArray) {
                    JSONObject item = JSONUtil.parseObj(obj);
                    userStories.add(PrdResultVO.UserStory.builder()
                            .id(item.getStr("id"))
                            .title(item.getStr("title"))
                            .description(item.getStr("description"))
                            .priority(item.getStr("priority"))
                            .acceptanceCriteria(item.getStr("acceptanceCriteria"))
                            .build());
                }
            }

            List<PrdResultVO.Module> modules = new ArrayList<>();
            JSONArray modulesArray = json.getJSONArray("modules");
            if (modulesArray != null) {
                for (Object obj : modulesArray) {
                    JSONObject item = JSONUtil.parseObj(obj);
                    List<String> features = new ArrayList<>();
                    JSONArray featuresArray = item.getJSONArray("features");
                    if (featuresArray != null) {
                        featuresArray.forEach(f -> features.add(f.toString()));
                    }
                    modules.add(PrdResultVO.Module.builder()
                            .name(item.getStr("name"))
                            .description(item.getStr("description"))
                            .features(features)
                            .build());
                }
            }

            return PrdResultVO.builder()
                    .title(json.getStr("title", ""))
                    .content(json.getStr("content", ""))
                    .requirementAnalysis(json.getStr("requirementAnalysis", ""))
                    .userStories(userStories)
                    .modules(modules)
                    .coreFlow(json.getStr("coreFlow", ""))
                    .acceptanceCriteria(json.getStr("acceptanceCriteria", ""))
                    .goals(parseList(json, "goals"))
                    .nonFunctionalRequirements(parseList(json, "nonFunctionalRequirements"))
                    .outOfScope(parseList(json, "outOfScope"))
                    .analytics(parseList(json, "analytics"))
                    .launchPlan(parseList(json, "launchPlan"))
                    .build();
        } catch (Exception e) {
            log.warn("解析PRD结果失败，返回原始内容: {}", e.getMessage());
            return PrdResultVO.builder()
                    .title("产品需求文档")
                    .content(content)
                    .requirementAnalysis("")
                    .userStories(new ArrayList<>())
                    .modules(new ArrayList<>())
                    .coreFlow("")
                    .acceptanceCriteria("")
                    .build();
        }
    }

    /**
     * 将 PRD 结构组装为 Markdown，供任务历史展示
     */
    private String toMarkdown(PrdResultVO prd) {
        StringBuilder md = new StringBuilder();
        if (hasText(prd.getTitle())) {
            md.append("# ").append(prd.getTitle().trim()).append("\n\n");
        }
        if (hasText(prd.getContent())) {
            md.append(prd.getContent().trim()).append("\n\n");
        }
        if (hasText(prd.getRequirementAnalysis())) {
            md.append("## 需求分析\n\n").append(prd.getRequirementAnalysis().trim()).append("\n\n");
        }
        if (prd.getUserStories() != null && !prd.getUserStories().isEmpty()) {
            md.append("## 用户故事\n\n").append(storiesBody(prd.getUserStories())).append("\n");
        }
        if (prd.getModules() != null && !prd.getModules().isEmpty()) {
            md.append("## 功能模块\n\n");
            for (PrdResultVO.Module module : prd.getModules()) {
                md.append("### ").append(nullToEmpty(module.getName())).append("\n\n");
                if (hasText(module.getDescription())) {
                    md.append(module.getDescription().trim()).append("\n\n");
                }
                if (module.getFeatures() != null) {
                    for (String feature : module.getFeatures()) {
                        if (hasText(feature)) {
                            md.append("- ").append(feature.trim()).append("\n");
                        }
                    }
                    md.append("\n");
                }
            }
        }
        if (hasText(prd.getCoreFlow())) {
            md.append("## 核心流程\n\n").append(prd.getCoreFlow().trim()).append("\n\n");
        }
        appendListSection(md, "非功能需求", prd.getNonFunctionalRequirements());
        appendListSection(md, "本期不做", prd.getOutOfScope());
        appendListSection(md, "埋点与指标", prd.getAnalytics());
        appendListSection(md, "上线与灰度", prd.getLaunchPlan());
        if (hasText(prd.getAcceptanceCriteria())) {
            md.append("## 验收标准\n\n").append(prd.getAcceptanceCriteria().trim()).append("\n");
        }
        return md.toString().trim();
    }

    private void appendListSection(StringBuilder md, String title, List<String> items) {
        if (items == null || items.isEmpty()) {
            return;
        }
        md.append("## ").append(title).append("\n\n");
        for (String item : items) {
            if (hasText(item)) {
                md.append("- ").append(item.trim()).append("\n");
            }
        }
        md.append("\n");
    }

    private List<String> parseList(JSONObject json, String key) {
        List<String> list = new ArrayList<>();
        JSONArray array = json.getJSONArray(key);
        if (array != null) {
            array.forEach(item -> {
                if (item != null) {
                    list.add(String.valueOf(item));
                }
            });
        }
        return list;
    }

    private String storiesToMarkdown(List<PrdResultVO.UserStory> stories) {
        return "# 用户故事\n\n" + storiesBody(stories).trim();
    }

    private String storiesBody(List<PrdResultVO.UserStory> stories) {
        StringBuilder sb = new StringBuilder();
        for (PrdResultVO.UserStory story : stories) {
            sb.append("- **");
            if (hasText(story.getId())) {
                sb.append(story.getId().trim()).append(" · ");
            }
            sb.append(nullToEmpty(story.getTitle())).append("**");
            if (hasText(story.getPriority())) {
                sb.append("（优先级：").append(story.getPriority().trim()).append("）");
            }
            sb.append("\n");
            if (hasText(story.getDescription())) {
                sb.append("  - 描述：").append(story.getDescription().trim()).append("\n");
            }
            if (hasText(story.getAcceptanceCriteria())) {
                sb.append("  - 验收标准：").append(story.getAcceptanceCriteria().trim()).append("\n");
            }
        }
        return sb.toString();
    }

    private GenerateResult buildTextResult(String markdown) {
        return GenerateResult.builder().content(markdown).build();
    }

    /**
     * 去除模型可能包裹的 ```json 代码块标记
     */
    private String stripCodeFence(String content) {
        if (content == null) {
            return "";
        }
        String text = content.trim();
        if (text.startsWith("```")) {
            int firstLineEnd = text.indexOf('\n');
            if (firstLineEnd > 0) {
                text = text.substring(firstLineEnd + 1);
            }
            if (text.endsWith("```")) {
                text = text.substring(0, text.length() - 3);
            }
        }
        return text.trim();
    }

    private void markFailedQuietly(Long taskId, Exception e) {
        try {
            genTaskService.markFailed(taskId, truncate(e.getMessage(), 500));
        } catch (Exception ex) {
            log.warn("标记PRD任务失败状态异常: taskId={}, {}", taskId, ex.getMessage());
        }
    }

    /** 任务失败退款：退款异常只记录日志，不覆盖原始业务异常 */
    private void refundQuietly(Long taskId, Long userId, String reason) {
        try {
            taskRefundService.refundTask(taskId, userId, reason);
        } catch (Exception ex) {
            log.warn("任务退款异常 taskId={}: {}", taskId, ex.getMessage());
        }
    }

    private boolean hasText(String str) {
        return str != null && !str.isBlank();
    }

    private String nullToEmpty(String str) {
        return str == null ? "" : str;
    }

    private Long requireUserId() {
        Long userId = SecurityUtil.currentUserId();
        if (userId == null) {
            throw new BusinessException(401, "请先登录");
        }
        return userId;
    }

    private String chatOrThrow(String system, String user, String action, boolean usePro) {
        try {
            return usePro ? deepSeekClient.chatPro(system, user) : deepSeekClient.chatFlash(system, user);
        } catch (Exception e) {
            log.error("{}失败: {}", action, e.getMessage(), e);
            throw new BusinessException(500, action + "失败: " + e.getMessage());
        }
    }

    /** PRD 结构化输出较长，限制 8192 tokens 并关闭思考，避免请求超时或截断 */
    private String chatPrdOrThrow(String system, String user, String action) {
        try {
            return deepSeekClient.chatFast(system, user, 8192);
        } catch (Exception e) {
            log.error("{}失败: {}", action, e.getMessage(), e);
            throw new BusinessException(500, action + "失败: " + e.getMessage());
        }
    }

    private String truncate(String str, int len) {
        if (str == null) return "";
        return str.length() > len ? str.substring(0, len) + "..." : str;
    }
}
