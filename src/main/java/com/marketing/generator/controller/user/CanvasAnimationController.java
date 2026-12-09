package com.marketing.generator.controller.user;

import cn.hutool.json.JSONArray;
import cn.hutool.json.JSONObject;
import cn.hutool.json.JSONUtil;
import com.marketing.generator.common.BusinessException;
import com.marketing.generator.common.Result;
import com.marketing.generator.common.SecurityUtil;
import com.marketing.generator.dto.CanvasAnimationRequest;
import com.marketing.generator.dto.CanvasAnimationResultVO;
import com.marketing.generator.dto.GenerateResult;
import com.marketing.generator.engine.PromptPolicy;
import com.marketing.generator.integration.DeepSeekClient;
import com.marketing.generator.service.FeaturePointsService;
import com.marketing.generator.service.GenTaskService;
import com.marketing.generator.service.MembershipBenefitService;
import com.marketing.generator.service.PointsService;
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
@Tag(name = "Canvas动画生成器")
@SecurityRequirement(name = "Bearer JWT")
@RestController
@RequestMapping("/api/canvas")
public class CanvasAnimationController {

    private static final String MODULE = "canvas";

    private final DeepSeekClient deepSeekClient;
    private final PointsService pointsService;
    private final FeaturePointsService featurePointsService;
    private final GenTaskService genTaskService;
    private final MembershipBenefitService membershipBenefitService;

    public CanvasAnimationController(DeepSeekClient deepSeekClient, PointsService pointsService,
                                     FeaturePointsService featurePointsService,
                                     GenTaskService genTaskService,
                                     MembershipBenefitService membershipBenefitService) {
        this.deepSeekClient = deepSeekClient;
        this.pointsService = pointsService;
        this.featurePointsService = featurePointsService;
        this.genTaskService = genTaskService;
        this.membershipBenefitService = membershipBenefitService;
    }

    @Operation(summary = "生成Canvas动画", description = "根据描述生成HTML Canvas动画代码，支持多种动画风格")
    @PostMapping("/animate")
    public Result<CanvasAnimationResultVO> generateAnimation(@RequestBody CanvasAnimationRequest req) {
        Long userId = requireUserId();
        if (req.getDescription() == null || req.getDescription().isBlank()) {
            throw new BusinessException(400, "description不能为空");
        }

        String style = req.getStyle() != null ? req.getStyle() : "modern";
        int width = req.getWidth() != null ? req.getWidth() : 800;
        int height = req.getHeight() != null ? req.getHeight() : 600;

        String featureCode = "canvas_animate";
        membershipBenefitService.requireFeature(userId, featureCode);
        int cost = featurePointsService.getCost(featureCode);
        if (cost > 0) {
            pointsService.deduct(userId, cost, null, DeepSeekClient.MODEL_PRO,
                    "生成Canvas动画: " + truncate(req.getDescription(), 50), MODULE);
        }
        Long taskId = genTaskService.createTask(userId, "canvas", "canvas_animate", featureCode,
                "生成Canvas动画", "Canvas动画", truncate(req.getDescription(), 50));

        String system = "你是一位前端动画专家。请根据用户描述生成HTML5 Canvas动画代码。\n" +
                "要求：\n" +
                "1. 生成完整的HTML文件，包含canvas元素和JavaScript动画逻辑\n" +
                "2. 使用requestAnimationFrame实现流畅动画\n" +
                "3. 代码必须可直接运行，不依赖外部资源\n" +
                "4. 动画风格要符合用户要求\n" +
                "5. 代码保持精简：避免重复样式和冗长注释，总代码不超过 400 行\n" +
                "6. 只输出一份完整 HTML 到 fullCode，不要拆成 htmlCode/cssCode/jsCode 重复生成\n" +
                PromptPolicy.JSON_ONLY + "\n" +
                "{\n" +
                "  \"fullCode\": \"完整的HTML文件代码\",\n" +
                "  \"description\": \"动画描述\",\n" +
                "  \"style\": \"" + style + "\",\n" +
                "  \"width\": " + width + ",\n" +
                "  \"height\": " + height + ",\n" +
                "  \"effects\": [\n" +
                "    {\"name\": \"效果名称\", \"type\": \"效果类型\", \"description\": \"效果描述\"}\n" +
                "  ]\n" +
                "}";

        String user = "动画描述：" + req.getDescription() + "\n风格：" + style +
                "\n画布尺寸：" + width + "x" + height;

        String content;
        CanvasAnimationResultVO animation;
        try {
            content = chatOrThrow(system, user, "生成Canvas动画");
            animation = parseAnimationResult(content, style, width, height);
            if (animation.getFullCode().isBlank() && animation.getHtmlCode().isBlank()
                    && animation.getCssCode().isBlank() && animation.getJsCode().isBlank()) {
                throw new BusinessException(500, "模型未返回有效动画代码，请重试");
            }
        } catch (RuntimeException e) {
            markFailedQuietly(taskId, e);
            throw e;
        }
        String savedContent = animation.getFullCode() != null && !animation.getFullCode().isBlank()
                ? animation.getFullCode() : content;
        genTaskService.markSuccess(taskId, GenerateResult.builder().content(savedContent).build());
        return Result.success(animation);
    }

    private CanvasAnimationResultVO parseAnimationResult(String content, String style, int width, int height) {
        String raw = content == null ? "" : content.trim();
        try {
            JSONObject json = JSONUtil.parseObj(stripCodeFence(raw));
            List<CanvasAnimationResultVO.AnimationEffect> effects = new ArrayList<>();
            JSONArray effectsArray = json.getJSONArray("effects");
            if (effectsArray != null) {
                for (Object obj : effectsArray) {
                    JSONObject eff = JSONUtil.parseObj(obj);
                    effects.add(CanvasAnimationResultVO.AnimationEffect.builder()
                            .name(eff.getStr("name"))
                            .type(eff.getStr("type"))
                            .description(eff.getStr("description"))
                            .build());
                }
            }
            String htmlCode = json.getStr("htmlCode", "");
            String cssCode = json.getStr("cssCode", "");
            String jsCode = json.getStr("jsCode", "");
            String fullCode = json.getStr("fullCode", "");
            // 模型有时只返回完整 HTML 而没有分字段，兜底放进 fullCode，避免页面全是"暂无代码"
            if (fullCode.isBlank() && htmlCode.isBlank() && cssCode.isBlank() && jsCode.isBlank()
                    && looksLikeHtml(raw)) {
                fullCode = stripCodeFence(raw);
            }
            return CanvasAnimationResultVO.builder()
                    .htmlCode(htmlCode)
                    .cssCode(cssCode)
                    .jsCode(jsCode)
                    .fullCode(fullCode)
                    .description(json.getStr("description", ""))
                    .style(json.getStr("style", style))
                    .width(json.getInt("width", width))
                    .height(json.getInt("height", height))
                    .effects(effects)
                    .build();
        } catch (Exception e) {
            log.warn("解析动画结果失败，返回原始内容: {}", e.getMessage());
            return CanvasAnimationResultVO.builder()
                    .htmlCode("")
                    .cssCode("")
                    .jsCode("")
                    .fullCode(stripCodeFence(raw))
                    .description("")
                    .style(style)
                    .width(width)
                    .height(height)
                    .effects(new ArrayList<>())
                    .build();
        }
    }

    /**
     * 去除模型可能包裹的 markdown 代码块标记（```json ... ```）。
     */
    private String stripCodeFence(String content) {
        String cleaned = content == null ? "" : content.trim();
        if (cleaned.startsWith("```")) {
            int firstLineEnd = cleaned.indexOf('\n');
            if (firstLineEnd > 0) {
                cleaned = cleaned.substring(firstLineEnd + 1);
            }
            if (cleaned.endsWith("```")) {
                cleaned = cleaned.substring(0, cleaned.length() - 3);
            }
        }
        return cleaned.trim();
    }

    private boolean looksLikeHtml(String text) {
        String lower = text.toLowerCase();
        return lower.contains("<html") || lower.contains("<canvas") || lower.contains("<!doctype");
    }

    private Long requireUserId() {
        Long userId = SecurityUtil.currentUserId();
        if (userId == null) {
            throw new BusinessException(401, "请先登录");
        }
        return userId;
    }

    /**
     * Canvas 代码输出较长，关闭思考并限制 8192 tokens，避免请求时间超过网关读超时返回 504。
     */
    private String chatOrThrow(String system, String user, String action) {
        try {
            return deepSeekClient.chatFast(system, user, 8192);
        } catch (Exception e) {
            log.error("{}失败: {}", action, e.getMessage(), e);
            throw new BusinessException(500, action + "失败: " + e.getMessage());
        }
    }

    /**
     * 生成失败时尽量把任务标记为失败，避免最近任务一直停留在进行中。
     */
    private void markFailedQuietly(Long taskId, Exception e) {
        try {
            genTaskService.markFailed(taskId, truncate(e.getMessage(), 500));
        } catch (Exception ex) {
            log.warn("标记Canvas任务失败状态异常: taskId={}, {}", taskId, ex.getMessage());
        }
    }

    private String truncate(String str, int len) {
        if (str == null) return "";
        return str.length() > len ? str.substring(0, len) + "..." : str;
    }
}
