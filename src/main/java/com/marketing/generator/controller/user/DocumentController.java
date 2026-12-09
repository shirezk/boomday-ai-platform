package com.marketing.generator.controller.user;

import cn.hutool.json.JSONArray;
import cn.hutool.json.JSONObject;
import cn.hutool.json.JSONUtil;
import com.marketing.generator.common.BusinessException;
import com.marketing.generator.common.Result;
import com.marketing.generator.common.SecurityUtil;
import com.marketing.generator.dto.DocumentGenerateRequest;
import com.marketing.generator.dto.GenerateResult;
import com.marketing.generator.dto.DocumentResultVO;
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
@Tag(name = "AI技术文档生成器")
@SecurityRequirement(name = "Bearer JWT")
@RestController
@RequestMapping("/api/document")
public class DocumentController {

    private static final String MODULE = "document";

    private final DeepSeekClient deepSeekClient;
    private final PointsService pointsService;
    private final FeaturePointsService featurePointsService;
    private final GenTaskService genTaskService;
    private final MembershipBenefitService membershipBenefitService;
    private final TaskRefundService taskRefundService;

    public DocumentController(DeepSeekClient deepSeekClient, PointsService pointsService,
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

    @Operation(summary = "生成技术文档", description = "根据代码或描述生成技术文档，支持API文档、架构设计文档、用户手册等")
    @PostMapping("/generate")
    public Result<DocumentResultVO> generate(@RequestBody DocumentGenerateRequest req) {
        Long userId = requireUserId();
        if (req.getDescription() == null || req.getDescription().isBlank()) {
            throw new BusinessException(400, "description不能为空");
        }

        String type = req.getType() != null ? req.getType() : "api";
        String language = req.getLanguage() != null ? req.getLanguage() : "zh";

        String featureCode = "document_generate";
        // 付费功能统一校验会员权益，避免只扣积分不校验权限
        membershipBenefitService.requireFeature(userId, featureCode);
        int cost = featurePointsService.getCost(featureCode);
        Long taskId = genTaskService.createTask(userId, "document", "document_generate", featureCode, "生成技术文档");
        pointsService.deduct(userId, cost, taskId, DeepSeekClient.MODEL_PRO,
                "生成技术文档: " + truncate(req.getDescription(), 50), MODULE);

        try {
            String docTypeName = getDocTypeName(type);
            String system = "你是一位资深技术文档专家。请根据用户提供的内容生成专业的" + docTypeName + "。\n" +
                    "文档结构要求：\n" + structureGuide(type) + "\n" +
                    "通用要求：\n" +
                    "1. sections 输出 3-10 个章节，每个章节 content 不超过 1500 字；不要重复整篇文档。\n" +
                    "2. 涉及接口时给出请求方法、路径、参数表、示例请求/响应与错误码。\n" +
                    "3. 无法确认的信息标注「待补充」，不得编造。\n" +
                    "4. 人类阅读内容跟随用户语言。\n" +
                    PromptPolicy.JSON_ONLY + "\n" +
                    "{\n" +
                    "  \"documentType\": \"" + type + "\",\n" +
                    "  \"title\": \"文档标题\",\n" +
                    "  \"sections\": [\n" +
                    "    {\"title\": \"章节标题\", \"content\": \"章节内容（Markdown）\", \"level\": 1}\n" +
                    "  ],\n" +
                    "  \"summary\": \"文档摘要（120字以内）\"\n" +
                    "}";

            String user = "文档类型：" + docTypeName + "\n语言：" + language + "\n内容/描述：\n" + req.getDescription();

            String content = chatDocumentOrThrow(system, user, "生成技术文档");
            genTaskService.markSuccess(taskId, GenerateResult.builder().content(content).build());
            return Result.success(parseDocumentResult(content));
        } catch (RuntimeException e) {
            refundQuietly(taskId, userId, "技术文档生成失败");
            throw e;
        }
    }

    @Operation(summary = "生成API文档", description = "根据代码或接口定义生成API文档")
    @PostMapping("/api")
    public Result<DocumentResultVO> generateApiDoc(@RequestBody DocumentGenerateRequest req) {
        req.setType("api");
        return generate(req);
    }

    @Operation(summary = "生成架构设计文档", description = "根据需求生成系统架构设计文档")
    @PostMapping("/architecture")
    public Result<DocumentResultVO> generateArchitectureDoc(@RequestBody DocumentGenerateRequest req) {
        req.setType("architecture");
        return generate(req);
    }

    @Operation(summary = "生成用户手册", description = "根据产品描述生成用户操作手册")
    @PostMapping("/manual")
    public Result<DocumentResultVO> generateManual(@RequestBody DocumentGenerateRequest req) {
        req.setType("manual");
        return generate(req);
    }

    private String getDocTypeName(String type) {
        return switch (type.toLowerCase()) {
            case "api" -> "API接口文档";
            case "architecture" -> "系统架构设计文档";
            case "manual" -> "用户操作手册";
            case "readme" -> "项目README文档";
            case "design" -> "技术设计文档";
            case "test" -> "测试用例文档";
            default -> "技术文档";
        };
    }

    private String structureGuide(String type) {
        return switch (type.toLowerCase()) {
            case "api" -> "接口说明、鉴权与限流、请求方法/路径、请求参数表、示例请求、示例响应、错误码、变更记录";
            case "architecture" -> "背景与目标、总体架构、模块职责、关键数据流、依赖与部署、风险与演进";
            case "manual" -> "适用人群、前置条件、操作步骤、常见问题、错误处理";
            case "readme" -> "项目简介、安装、配置、运行、目录结构、常见问题、贡献指南";
            case "design" -> "背景、方案对比、详细设计、接口与数据、风险与取舍";
            case "test" -> "测试范围、测试环境、用例表、预期结果、回归清单";
            default -> "背景与目标、核心内容、使用说明、注意事项";
        };
    }

    private DocumentResultVO parseDocumentResult(String content) {
        try {
            JSONObject json = JSONUtil.parseObj(content);
            List<DocumentResultVO.Section> sections = new ArrayList<>();
            JSONArray sectionsArray = json.getJSONArray("sections");
            if (sectionsArray != null) {
                for (Object obj : sectionsArray) {
                    JSONObject sec = JSONUtil.parseObj(obj);
                    sections.add(DocumentResultVO.Section.builder()
                            .title(sec.getStr("title"))
                            .content(sec.getStr("content"))
                            .level(sec.getInt("level", 1))
                            .build());
                }
            }
            String documentContent = json.getStr("content", "");
            if (documentContent == null || documentContent.isBlank()) {
                documentContent = assembleMarkdown(json.getStr("title", ""), sections);
            }
            return DocumentResultVO.builder()
                    .documentType(json.getStr("documentType", "api"))
                    .title(json.getStr("title", ""))
                    .content(documentContent)
                    .sections(sections)
                    .summary(json.getStr("summary", ""))
                    .build();
        } catch (Exception e) {
            log.warn("解析文档结果失败，返回原始内容: {}", e.getMessage());
            return DocumentResultVO.builder()
                    .documentType("api")
                    .title("技术文档")
                    .content(content)
                    .sections(new ArrayList<>())
                    .summary("")
                    .build();
        }
    }

    /** 章节内容由服务端组装，避免模型重复生成整篇 Markdown 造成截断 */
    private String assembleMarkdown(String title, List<DocumentResultVO.Section> sections) {
        StringBuilder md = new StringBuilder();
        if (title != null && !title.isBlank()) {
            md.append("# ").append(title.trim()).append("\n\n");
        }
        for (DocumentResultVO.Section section : sections) {
            if (section.getTitle() != null && !section.getTitle().isBlank()) {
                md.append("## ").append(section.getTitle().trim()).append("\n\n");
            }
            if (section.getContent() != null && !section.getContent().isBlank()) {
                md.append(section.getContent().trim()).append("\n\n");
            }
        }
        return md.toString().trim();
    }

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

    /** 技术文档结构化输出较长，限制 8192 tokens 并关闭思考，降低截断与超时风险 */
    private String chatDocumentOrThrow(String system, String user, String action) {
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
