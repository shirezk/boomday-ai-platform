package com.marketing.generator.controller.user;

import cn.hutool.json.JSONArray;
import cn.hutool.json.JSONObject;
import cn.hutool.json.JSONUtil;
import com.marketing.generator.common.BusinessException;
import com.marketing.generator.common.Result;
import com.marketing.generator.common.SecurityUtil;
import com.marketing.generator.dto.CodeReviewResultVO;
import com.marketing.generator.dto.GenerateResult;
import com.marketing.generator.dto.CodeTaskRequest;
import com.marketing.generator.dto.CodeTaskResultVO;
import com.marketing.generator.dto.CodeTestResultVO;
import com.marketing.generator.dto.CodeRefactorResultVO;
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

/**
 * AI 代码助手模块：代码生成/解释/优化/添加注释/审查
 */
@Slf4j
@Tag(name = "AI代码助手")
@SecurityRequirement(name = "Bearer JWT")
@RestController
@RequestMapping("/api/code")
public class CodeAssistantController {

    private static final String MODULE = "code";

    private final DeepSeekClient deepSeekClient;
    private final PointsService pointsService;
    private final FeaturePointsService featurePointsService;
    private final GenTaskService genTaskService;
    private final MembershipBenefitService membershipBenefitService;
    private final TaskRefundService taskRefundService;

    public CodeAssistantController(DeepSeekClient deepSeekClient, PointsService pointsService,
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

    @Operation(summary = "代码生成", description = "根据自然语言描述生成代码及解释")
    @PostMapping("/generate")
    public Result<CodeTaskResultVO> generate(@RequestBody CodeTaskRequest req) {
        Long userId = requireUserId();
        if (req.getDescription() == null || req.getDescription().isBlank()) {
            throw new BusinessException(400, "description不能为空");
        }
        String language = normalizeLanguage(req.getLanguage());

        String featureCode = "code_generate";
        // 付费功能统一校验会员权益，避免只扣积分不校验权限
        membershipBenefitService.requireFeature(userId, featureCode);
        int cost = featurePointsService.getCost(featureCode);
        Long taskId = genTaskService.createTask(userId, "code", "code_generate", featureCode, "代码生成");
        pointsService.deduct(userId, cost, taskId, DeepSeekClient.MODEL_PRO,
                "代码生成: " + truncate(req.getDescription(), 50), MODULE);

        try {
            String system = "你是一位资深" + language + "工程师。根据用户的自然语言描述生成高质量、可直接运行的" + language
                    + "代码。\n" + PromptPolicy.RUNNABLE_CODE + "\n"
                    + "若用户未指定版本，按主流稳定版本实现并在 explanation 中说明。\n"
                    + PromptPolicy.JSON_ONLY + "\n"
                    + "{\"code\":\"生成的代码\",\"explanation\":\"代码说明（含假设与边界处理）\","
                    + "\"languageVersion\":\"语言版本与框架\",\"entryPoint\":\"可运行入口\","
                    + "\"dependencies\":\"依赖清单\"}";
            String user = "编程语言: " + language + "\n"
                    + (req.getLanguageVersion() == null ? "" : "语言版本: " + req.getLanguageVersion() + "\n")
                    + (req.getFramework() == null ? "" : "框架/依赖: " + req.getFramework() + "\n")
                    + "需求描述: " + req.getDescription();

            String content = chatOrThrow(system, user, "代码生成", true);

            CodeTaskResultVO vo = new CodeTaskResultVO();
            vo.setPointsCost(cost);
            JSONObject json = tryParseJson(content);
            if (json != null) {
                vo.setCode(json.getStr("code"));
                vo.setExplanation(json.getStr("explanation"));
                vo.setLanguageVersion(json.getStr("languageVersion"));
                vo.setEntryPoint(json.getStr("entryPoint"));
                vo.setDependencies(json.getStr("dependencies"));
            } else {
                vo.setCode(stripCodeFence(content));
                vo.setExplanation("");
            }
            genTaskService.markSuccess(taskId, GenerateResult.builder().content(content).build());
            return Result.success(vo);
        } catch (RuntimeException e) {
            refundQuietly(taskId, userId, "代码生成失败");
            throw e;
        }
    }

    @Operation(summary = "代码解释", description = "逐行解释给定代码的功能")
    @PostMapping("/explain")
    public Result<CodeTaskResultVO> explain(@RequestBody CodeTaskRequest req) {
        Long userId = requireUserId();
        String code = requireCode(req.getCode());
        String language = normalizeLanguage(req.getLanguage());

        String featureCode = "code_explain";
        // 付费功能统一校验会员权益
        membershipBenefitService.requireFeature(userId, featureCode);
        int cost = featurePointsService.getCost(featureCode);
        Long taskId = genTaskService.createTask(userId, "code", "code_explain", featureCode, "代码解释");
        pointsService.deduct(userId, cost, taskId, DeepSeekClient.MODEL_FLASH,
                "代码解释: " + truncate(code, 50), MODULE);

        try {
            String system = "你是一位资深" + language + "工程师。请对用户提供的代码进行逐行解释，"
                    + "使用 Markdown 格式输出，清晰说明每一段/每一行的作用、关键逻辑与潜在注意点。";
            String user = "编程语言: " + language + "\n代码:\n" + code;

            String content = chatOrThrow(system, user, "代码解释", false);

            CodeTaskResultVO vo = new CodeTaskResultVO();
            vo.setPointsCost(cost);
            vo.setCode(code);
            vo.setExplanation(content);
            genTaskService.markSuccess(taskId, GenerateResult.builder().content(content).build());
            return Result.success(vo);
        } catch (RuntimeException e) {
            refundQuietly(taskId, userId, "代码解释失败");
            throw e;
        }
    }

    @Operation(summary = "代码优化", description = "优化给定代码并返回优化说明")
    @PostMapping("/optimize")
    public Result<CodeTaskResultVO> optimize(@RequestBody CodeTaskRequest req) {
        Long userId = requireUserId();
        String code = requireCode(req.getCode());
        String language = normalizeLanguage(req.getLanguage());

        String featureCode = "code_optimize";
        // 付费功能统一校验会员权益
        membershipBenefitService.requireFeature(userId, featureCode);
        int cost = featurePointsService.getCost(featureCode);
        Long taskId = genTaskService.createTask(userId, "code", "code_optimize", featureCode, "代码优化");
        pointsService.deduct(userId, cost, taskId, DeepSeekClient.MODEL_PRO,
                "代码优化: " + truncate(code, 50), MODULE);

        try {
            String system = "你是一位资深" + language + "工程师。请优化用户提供的代码，使其更高效、可读、健壮。\n"
                    + "必须保持公开 API 与既有行为不变；补充完整的 import、错误处理与边界条件。\n"
                    + "只返回 JSON：{\"code\":\"优化后的代码\",\"suggestions\":\"优化说明与行为变更清单\"}。\n"
                    + PromptPolicy.JSON_ONLY;
            String user = "编程语言: " + language + "\n原始代码:\n" + code;

            String content = chatOrThrow(system, user, "代码优化", true);

            CodeTaskResultVO vo = new CodeTaskResultVO();
            vo.setPointsCost(cost);
            JSONObject json = tryParseJson(content);
            if (json != null) {
                vo.setCode(json.getStr("code"));
                vo.setSuggestions(json.getStr("suggestions"));
            } else {
                vo.setCode(stripCodeFence(content));
                vo.setSuggestions("");
            }
            genTaskService.markSuccess(taskId, GenerateResult.builder().content(content).build());
            return Result.success(vo);
        } catch (RuntimeException e) {
            refundQuietly(taskId, userId, "代码优化失败");
            throw e;
        }
    }

    @Operation(summary = "添加注释", description = "为给定代码添加详细注释")
    @PostMapping("/comment")
    public Result<CodeTaskResultVO> comment(@RequestBody CodeTaskRequest req) {
        Long userId = requireUserId();
        String code = requireCode(req.getCode());
        String language = normalizeLanguage(req.getLanguage());

        String featureCode = "code_comment";
        // 付费功能统一校验会员权益
        membershipBenefitService.requireFeature(userId, featureCode);
        int cost = featurePointsService.getCost(featureCode);
        Long taskId = genTaskService.createTask(userId, "code", "code_comment", featureCode, "添加注释");
        pointsService.deduct(userId, cost, taskId, DeepSeekClient.MODEL_FLASH,
                "添加注释: " + truncate(code, 50), MODULE);

        try {
            String system = "你是一位资深" + language + "工程师。请为用户提供的代码添加清晰的中文注释，"
                    + "包括函数级说明与关键行注释，保持原有逻辑与公开 API 不变。直接输出带注释的代码，"
                    + "不要使用 markdown 代码块标记，不要输出多余说明文字。";
            String user = "编程语言: " + language + "\n代码:\n" + code;

            String content = chatOrThrow(system, user, "添加注释", false);

            CodeTaskResultVO vo = new CodeTaskResultVO();
            vo.setPointsCost(cost);
            vo.setCode(stripCodeFence(content));
            vo.setExplanation("已为代码添加注释");
            genTaskService.markSuccess(taskId, GenerateResult.builder().content(content).build());
            return Result.success(vo);
        } catch (RuntimeException e) {
            refundQuietly(taskId, userId, "添加注释失败");
            throw e;
        }
    }

    @Operation(summary = "代码审查", description = "审查代码并返回评分、问题列表与修复建议")
    @PostMapping("/review")
    public Result<CodeReviewResultVO> review(@RequestBody CodeTaskRequest req) {
        Long userId = requireUserId();
        String code = requireCode(req.getCode());
        String language = normalizeLanguage(req.getLanguage());

        String featureCode = "code_review";
        // 付费功能统一校验会员权益
        membershipBenefitService.requireFeature(userId, featureCode);
        int cost = featurePointsService.getCost(featureCode);
        Long taskId = genTaskService.createTask(userId, "code", "code_review", featureCode, "代码审查");
        pointsService.deduct(userId, cost, taskId, DeepSeekClient.MODEL_PRO,
                "代码审查: " + truncate(code, 50), MODULE);

        try {
            String system = "你是一位严谨的" + language + "代码审查专家。请审查用户提供的代码，"
                    + "从 bug、安全、性能、风格四个维度找出问题并评分。\n"
                    + "每条问题必须给出：类型、严重度、行号或代码片段（location/evidence）、问题描述、修复建议。\n"
                    + "summary 必须说明评分理由与优先修复顺序。\n"
                    + PromptPolicy.JSON_ONLY + "\n"
                    + "{\"score\": 0, \"summary\": \"总体评价与评分理由\", "
                    + "\"issues\": [{\"type\": \"bug|安全|性能|风格\", \"severity\": \"high|medium|low\", "
                    + "\"location\": \"行号或函数名\", \"evidence\": \"代码片段\", "
                    + "\"description\": \"问题描述\", \"suggestion\": \"修复建议\"}]}\n"
                    + "若无问题，issues 返回空数组。";
            String user = "编程语言: " + language + "\n代码:\n" + code;

            String content = chatOrThrow(system, user, "代码审查", true);

            CodeReviewResultVO vo = new CodeReviewResultVO();
            vo.setPointsCost(cost);
            String jsonStr = stripCodeFence(content);
            JSONObject json;
            try {
                json = JSONUtil.parseObj(jsonStr);
            } catch (Exception e) {
                log.warn("代码审查结果 JSON 解析失败, 原始内容: {}", content);
                throw new BusinessException(500, "代码审查结果解析失败");
            }

            Integer score = json.getInt("score");
            vo.setScore(score != null ? score : 80);
            vo.setSummary(json.getStr("summary", ""));

            List<CodeReviewResultVO.Issue> issues = new ArrayList<>();
            JSONArray arr = json.getJSONArray("issues");
            if (arr != null) {
                for (Object item : arr) {
                    if (!(item instanceof JSONObject obj)) {
                        continue;
                    }
                    CodeReviewResultVO.Issue issue = new CodeReviewResultVO.Issue();
                    issue.setType(obj.getStr("type", "风格"));
                    issue.setSeverity(obj.getStr("severity", "low"));
                    issue.setLocation(obj.getStr("location", ""));
                    issue.setDescription(obj.getStr("description", ""));
                    issue.setSuggestion(obj.getStr("suggestion", ""));
                    issue.setEvidence(obj.getStr("evidence", ""));
                    issues.add(issue);
                }
            }
            vo.setIssues(issues);
            genTaskService.markSuccess(taskId, GenerateResult.builder().content(content).build());
            return Result.success(vo);
        } catch (RuntimeException e) {
            refundQuietly(taskId, userId, "代码审查失败");
            throw e;
        }
    }

    @Operation(summary = "生成测试用例", description = "为给定代码生成单元测试用例和测试代码")
    @PostMapping("/test")
    public Result<CodeTestResultVO> generateTest(@RequestBody CodeTaskRequest req) {
        Long userId = requireUserId();
        String code = requireCode(req.getCode());
        String language = normalizeLanguage(req.getLanguage());

        String featureCode = "code_test";
        // 付费功能统一校验会员权益
        membershipBenefitService.requireFeature(userId, featureCode);
        int cost = featurePointsService.getCost(featureCode);
        Long taskId = genTaskService.createTask(userId, "code", "code_test", featureCode, "生成测试用例");
        pointsService.deduct(userId, cost, taskId, DeepSeekClient.MODEL_PRO,
                "生成测试用例: " + truncate(code, 50), MODULE);

        try {
            String system = "你是一位资深" + language + "测试工程师。请为用户提供的代码生成可直接运行的完整单元测试。\n"
                    + "要求：包含完整 import 与测试框架依赖；覆盖正常、边界、异常三类场景；测试代码不得依赖未声明的外部服务。\n"
                    + PromptPolicy.JSON_ONLY + "\n"
                    + "{\"testFramework\": \"测试框架名(如JUnit/Pytest/GoTest/Jest)\",\n"
                    + "\"testCode\": \"完整的测试代码\",\n"
                    + "\"testCases\": [\n"
                    + "{\"id\": 1, \"name\": \"用例名称\", \"type\": \"normal|edge|corner|exception\",\n"
                    + " \"input\": \"输入描述\", \"expected\": \"预期输出\", \"purpose\": \"测试目的\"}\n"
                    + "],\n"
                    + "\"coverageEstimate\": \"测试覆盖率预估\",\n"
                    + "\"executionNote\": \"执行命令与前置条件\"}";
            String user = "编程语言: " + language + "\n代码:\n" + code;

            String content = chatOrThrow(system, user, "生成测试用例", true);

            genTaskService.markSuccess(taskId, GenerateResult.builder().content(content).build());
            return Result.success(parseTestResult(code, content));
        } catch (RuntimeException e) {
            refundQuietly(taskId, userId, "生成测试用例失败");
            throw e;
        }
    }

    @Operation(summary = "重构建议", description = "分析代码并提供重构建议和重构后的代码")
    @PostMapping("/refactor")
    public Result<CodeRefactorResultVO> refactor(@RequestBody CodeTaskRequest req) {
        Long userId = requireUserId();
        String code = requireCode(req.getCode());
        String language = normalizeLanguage(req.getLanguage());

        String featureCode = "code_refactor";
        // 付费功能统一校验会员权益
        membershipBenefitService.requireFeature(userId, featureCode);
        int cost = featurePointsService.getCost(featureCode);
        Long taskId = genTaskService.createTask(userId, "code", "code_refactor", featureCode, "代码重构");
        pointsService.deduct(userId, cost, taskId, DeepSeekClient.MODEL_PRO,
                "代码重构建议: " + truncate(code, 50), MODULE);

        try {
            String system = "你是一位资深" + language + "架构师。请分析用户提供的代码并提供重构建议。"
                    + "重构必须保持公开 API 与既有行为不变，并在 summary 中列出行为不变的验证方式。\n"
                    + PromptPolicy.JSON_ONLY + "\n"
                    + "{\"refactoredCode\": \"重构后的代码\",\n"
                    + "\"refactorLevel\": \"none|simple|medium|major\",\n"
                    + "\"summary\": \"重构摘要与行为不变说明\",\n"
                    + "\"suggestions\": [\n"
                    + "{\"type\": \"extract_method|extract_class|rename|variable_improve|method_improve|architecture|other\",\n"
                    + " \"priority\": \"high|medium|low\", \"title\": \"建议标题\", \"description\": \"详细说明\",\n"
                    + " \"before\": \"重构前代码\", \"after\": \"重构后代码\", \"benefit\": \"预期收益\"}\n"
                    + "],\n"
                    + "\"benefits\": [\"收益1\"]}";
            String user = "编程语言: " + language + "\n原始代码:\n" + code;

            String content = chatOrThrow(system, user, "重构建议", true);

            genTaskService.markSuccess(taskId, GenerateResult.builder().content(content).build());
            return Result.success(parseRefactorResult(code, content));
        } catch (RuntimeException e) {
            refundQuietly(taskId, userId, "代码重构失败");
            throw e;
        }
    }

    // ============================================================
    // 私有方法
    // ============================================================

    /** 任务失败退款：退款异常只记录日志，不覆盖原始业务异常 */
    private void refundQuietly(Long taskId, Long userId, String reason) {
        try {
            taskRefundService.refundTask(taskId, userId, reason);
        } catch (Exception ex) {
            log.warn("任务退款异常 taskId={}: {}", taskId, ex.getMessage());
        }
    }

    private Long requireUserId() {
        Long userId = SecurityUtil.currentUserId();
        if (userId == null) {
            throw new BusinessException(401, "未登录");
        }
        return userId;
    }

    private String requireCode(String code) {
        if (code == null || code.isBlank()) {
            throw new BusinessException(400, "code不能为空");
        }
        return code;
    }

    private String normalizeLanguage(String language) {
        if (language == null || language.isBlank()) {
            return "Python";
        }
        return language.trim();
    }

    private String chatOrThrow(String system, String user, String scene, boolean usePro) {
        try {
            String content = usePro
                    ? deepSeekClient.chatPro(system, user)
                    : deepSeekClient.chatFlash(system, user);
            if (content == null || content.isBlank()) {
                throw new BusinessException(500, scene + "服务返回空内容");
            }
            return content;
        } catch (BusinessException e) {
            throw e;
        } catch (Exception e) {
            log.error("调用 LLM {} 失败", scene, e);
            throw new BusinessException(500, scene + "服务暂时不可用: " + e.getMessage());
        }
    }

    /**
     * 尝试解析 JSON，失败返回 null
     */
    private JSONObject tryParseJson(String content) {
        try {
            return JSONUtil.parseObj(stripCodeFence(content));
        } catch (Exception e) {
            return null;
        }
    }

    /**
     * 去除 LLM 可能返回的 markdown 代码块标记 (```json ... ``` 或 ```lang ... ```)
     */
    private String stripCodeFence(String content) {
        if (content == null) {
            return "";
        }
        String trimmed = content.trim();
        if (trimmed.startsWith("```")) {
            int firstNewline = trimmed.indexOf('\n');
            if (firstNewline > 0) {
                trimmed = trimmed.substring(firstNewline + 1);
            }
            int lastFence = trimmed.lastIndexOf("```");
            if (lastFence >= 0) {
                trimmed = trimmed.substring(0, lastFence);
            }
            trimmed = trimmed.trim();
        }
        return trimmed;
    }

    private static String truncate(String s, int max) {
        if (s == null) return "";
        return s.length() > max ? s.substring(0, max) + "..." : s;
    }

    private CodeTestResultVO parseTestResult(String originalCode, String content) {
        try {
            JSONObject json = JSONUtil.parseObj(stripCodeFence(content));
            List<CodeTestResultVO.TestCase> testCases = new ArrayList<>();
            JSONArray arr = json.getJSONArray("testCases");
            if (arr != null) {
                for (Object item : arr) {
                    if (!(item instanceof JSONObject obj)) continue;
                    testCases.add(CodeTestResultVO.TestCase.builder()
                            .id(obj.getInt("id"))
                            .name(obj.getStr("name"))
                            .type(obj.getStr("type"))
                            .input(obj.getStr("input"))
                            .expected(obj.getStr("expected"))
                            .purpose(obj.getStr("purpose"))
                            .build());
                }
            }
            return CodeTestResultVO.builder()
                    .originalCode(originalCode)
                    .testFramework(json.getStr("testFramework"))
                    .testCode(json.getStr("testCode"))
                    .testCases(testCases)
                    .coverageEstimate(json.getStr("coverageEstimate"))
                    .executionNote(json.getStr("executionNote"))
                    .build();
        } catch (Exception e) {
            log.warn("解析测试用例结果失败: {}", e.getMessage());
            return CodeTestResultVO.builder()
                    .originalCode(originalCode)
                    .testCode(stripCodeFence(content))
                    .testCases(new ArrayList<>())
                    .build();
        }
    }

    private CodeRefactorResultVO parseRefactorResult(String originalCode, String content) {
        try {
            JSONObject json = JSONUtil.parseObj(stripCodeFence(content));
            List<CodeRefactorResultVO.RefactorSuggestion> suggestions = new ArrayList<>();
            JSONArray arr = json.getJSONArray("suggestions");
            if (arr != null) {
                for (Object item : arr) {
                    if (!(item instanceof JSONObject obj)) continue;
                    suggestions.add(CodeRefactorResultVO.RefactorSuggestion.builder()
                            .type(obj.getStr("type"))
                            .priority(obj.getStr("priority"))
                            .title(obj.getStr("title"))
                            .description(obj.getStr("description"))
                            .before(obj.getStr("before"))
                            .after(obj.getStr("after"))
                            .benefit(obj.getStr("benefit"))
                            .build());
                }
            }
            List<String> benefits = new ArrayList<>();
            JSONArray benefitsArr = json.getJSONArray("benefits");
            if (benefitsArr != null) {
                for (Object item : benefitsArr) {
                    benefits.add(String.valueOf(item));
                }
            }
            return CodeRefactorResultVO.builder()
                    .originalCode(originalCode)
                    .refactoredCode(json.getStr("refactoredCode"))
                    .refactorLevel(json.getStr("refactorLevel"))
                    .summary(json.getStr("summary"))
                    .suggestions(suggestions)
                    .benefits(benefits)
                    .build();
        } catch (Exception e) {
            log.warn("解析重构结果失败: {}", e.getMessage());
            return CodeRefactorResultVO.builder()
                    .originalCode(originalCode)
                    .refactoredCode(stripCodeFence(content))
                    .suggestions(new ArrayList<>())
                    .benefits(new ArrayList<>())
                    .build();
        }
    }
}
