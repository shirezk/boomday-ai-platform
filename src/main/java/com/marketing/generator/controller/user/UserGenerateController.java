package com.marketing.generator.controller.user;

import com.marketing.generator.common.BusinessException;
import com.marketing.generator.common.Result;
import com.marketing.generator.common.SecurityUtil;
import com.marketing.generator.entity.FeaturePoints;
import com.marketing.generator.entity.SysPlatformChannel;
import com.marketing.generator.dto.BatchGenerateResult;
import com.marketing.generator.dto.GenerateRequest;
import com.marketing.generator.dto.GenerateResult;
import com.marketing.generator.dto.ImagePromptRequest;
import com.marketing.generator.dto.LlmModelOptionVO;
import com.marketing.generator.dto.PlatformOption;
import com.marketing.generator.dto.PointsLogPageQuery;
import com.marketing.generator.dto.PointsLogVO;
import com.marketing.generator.dto.ContentOptimizeResultVO;
import com.marketing.generator.dto.FieldAssistRequest;
import com.marketing.generator.service.FeaturePointsService;
import com.marketing.generator.service.FieldAssistService;
import com.marketing.generator.service.GenerateFacade;
import com.marketing.generator.service.MembershipBenefitService;
import com.marketing.generator.service.ImagePromptService;
import com.marketing.generator.security.ExperienceQuota;
import com.marketing.generator.service.LlmModelService;
import com.marketing.generator.service.PermissionService;
import com.marketing.generator.service.PlatformChannelService;
import com.marketing.generator.service.PointsService;
import com.marketing.generator.service.StreamGenerateService;
import com.marketing.generator.service.UserLlmService;
import com.marketing.generator.service.content.ContentOptimizeService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springdoc.core.annotations.ParameterObject;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;

import java.util.List;

@Tag(name = "内容生成")
@SecurityRequirement(name = "Bearer JWT")
@RestController
@RequestMapping("/api/user")
public class UserGenerateController {

    private final GenerateFacade generateFacade;
    private final UserLlmService userLlmService;
    private final LlmModelService llmModelService;
    private final PointsService pointsService;
    private final PermissionService permissionService;
    private final PlatformChannelService platformChannelService;
    private final ImagePromptService imagePromptService;
    private final FeaturePointsService featurePointsService;
    private final ContentOptimizeService contentOptimizeService;
    private final MembershipBenefitService membershipBenefitService;
    private final StreamGenerateService streamGenerateService;
    private final FieldAssistService fieldAssistService;

    public UserGenerateController(GenerateFacade generateFacade, UserLlmService userLlmService,
                                  LlmModelService llmModelService, PointsService pointsService,
                                  PermissionService permissionService,
                                  PlatformChannelService platformChannelService,
                                  ImagePromptService imagePromptService,
                                  FeaturePointsService featurePointsService,
                                  ContentOptimizeService contentOptimizeService,
                                  MembershipBenefitService membershipBenefitService,
                                  StreamGenerateService streamGenerateService,
                                  FieldAssistService fieldAssistService) {
        this.generateFacade = generateFacade;
        this.userLlmService = userLlmService;
        this.llmModelService = llmModelService;
        this.pointsService = pointsService;
        this.permissionService = permissionService;
        this.platformChannelService = platformChannelService;
        this.imagePromptService = imagePromptService;
        this.featurePointsService = featurePointsService;
        this.contentOptimizeService = contentOptimizeService;
        this.membershipBenefitService = membershipBenefitService;
        this.streamGenerateService = streamGenerateService;
        this.fieldAssistService = fieldAssistService;
    }

    @Operation(summary = "生成内容", description = "依据品牌/平台/热点等参数生成营销内容，自动记录任务并校验权限")
    @PostMapping("/generate")
    @com.marketing.generator.security.RateLimit(name = "generate", limit = 20, windowSeconds = 60)
    public Result<GenerateResult> generate(@RequestBody @Valid GenerateRequest req) {
        return Result.success(generateFacade.generate(req, SecurityUtil.currentUserId()));
    }

    @Operation(summary = "一稿多平台批量生成", description = "A3：对 platforms 列表中的每个平台复用单平台生成管线，逐平台独立执行，结果按平台分组返回")
    @PostMapping("/generate/batch")
    @com.marketing.generator.security.RateLimit(name = "generate", limit = 20, windowSeconds = 60)
    public Result<BatchGenerateResult> generateBatch(@RequestBody @Valid GenerateRequest req) {
        return Result.success(generateFacade.generateBatch(req, SecurityUtil.currentUserId()));
    }

    @Operation(summary = "A8 流式生成（SSE）", description = "同步流式返回文本内容，走 LLM 网关；不支持配图/视频，不进入异步任务队列")
    @PostMapping(value = "/generate/stream", produces = org.springframework.http.MediaType.TEXT_EVENT_STREAM_VALUE)
    @com.marketing.generator.security.RateLimit(name = "generate", limit = 20, windowSeconds = 60)
    public org.springframework.web.servlet.mvc.method.annotation.SseEmitter generateStream(
            @RequestBody @Valid GenerateRequest req) {
        return streamGenerateService.stream(req, SecurityUtil.currentUserId());
    }

    @Operation(summary = "表单字段 AI 帮写", description = "为工作流表单的单个字段生成内容，只返回字段值，不生成完整营销报告；支持品牌/品类联网检索")
    @PostMapping("/generate/field-assist")
    @com.marketing.generator.security.RateLimit(name = "field_assist", limit = 30, windowSeconds = 60)
    @ExperienceQuota("text")
    public Result<java.util.Map<String, Object>> fieldAssist(@RequestBody @Valid FieldAssistRequest req) {
        return Result.success(fieldAssistService.assist(req, SecurityUtil.currentUserId()));
    }

    @Operation(summary = "内容优化", description = "对文本内容进行排版美化、文案润色和格式优化")
    @PostMapping("/generate/optimize")
    public Result<ContentOptimizeResultVO> optimizeContent(@RequestBody java.util.Map<String, String> body) {
        Long userId = SecurityUtil.currentUserId();
        if (userId == null) {
            throw new BusinessException(401, "未登录");
        }
        String content = body == null ? null : body.get("content");
        String contentType = body == null ? null : body.get("contentType");
        String goal = body == null ? null : body.get("goal");
        if (content == null || content.isBlank()) {
            throw new BusinessException(400, "内容不能为空");
        }
        String featureCode = "content_optimize";
        membershipBenefitService.requireFeature(userId, featureCode);
        int cost = featurePointsService.getCost(featureCode);
        if (cost > 0) {
            pointsService.deduct(userId, cost, null, null, "内容优化", featureCode);
        }
        return Result.success(contentOptimizeService.optimize(content, contentType, goal));
    }

    @Operation(summary = "AI代写生图提示词", description = "根据用户输入的描述，调用LLM生成专业的英文生图prompt")
    @PostMapping("/generate/image-prompt")
    @ExperienceQuota("text")
    public Result<java.util.Map<String, Object>> generateImagePrompt(@RequestBody @Valid ImagePromptRequest req) {
        Long userId = SecurityUtil.currentUserId();
        String featureCode = "image_prompt_generate";
        membershipBenefitService.requireFeature(userId, featureCode);
        int cost = featurePointsService.getCost(featureCode);
        if (cost > 0) {
            pointsService.deduct(userId, cost, null, null, "AI代写生图提示词", featureCode);
        }
        String prompt = imagePromptService.generateImagePrompt(req.getDescription(), userId);
        java.util.Map<String, Object> data = new java.util.HashMap<>();
        data.put("prompt", prompt);
        return Result.success(data);
    }

    @Operation(summary = "查询当前用户可用平台选项", description = "按用户已授权权限过滤，返回可用的平台及参数选项")
    @GetMapping("/generate/permissions")
    public Result<List<PlatformOption>> permissions() {
        return Result.success(generateFacade.availablePlatforms(SecurityUtil.currentUserId()));
    }

    @Operation(summary = "查询当前用户功能权限码列表", description = "返回当前登录用户拥有的全部功能权限码（合并手动授权与会员等级权益）")
    @GetMapping("/feature-permissions")
    public Result<List<String>> featurePermissions() {
        Long userId = SecurityUtil.currentUserId();
        if (userId == null) {
            throw new BusinessException(401, "未登录");
        }
        return Result.success(permissionService.getPermissionCodesByUserId(userId));
    }

    @Operation(summary = "查询平台启用频道列表", description = "返回指定平台的启用频道列表")
    @GetMapping("/generate/channels")
    public Result<List<SysPlatformChannel>> channels(
            @Parameter(description = "平台") @RequestParam String platform) {
        return Result.success(platformChannelService.listEnabledByPlatform(platform));
    }

    @Operation(summary = "查询当前用户可用LLM模型列表", description = "按用户已授权权限过滤，返回可用的LLM模型选项")
    @GetMapping("/generate/llm-models")
    public Result<List<LlmModelOptionVO>> llmModels() {
        return Result.success(userLlmService.getAvailableModels(SecurityUtil.currentUserId()));
    }

    @Operation(summary = "查询可用图片模型列表", description = "返回所有已启用的图片生成模型选项")
    @GetMapping("/generate/image-models")
    public Result<List<LlmModelOptionVO>> imageModels() {
        return Result.success(llmModelService.getEnabledByType("image").stream()
                .map(LlmModelOptionVO::from)
                .collect(java.util.stream.Collectors.toList()));
    }

    @Operation(summary = "查询可用视频模型列表", description = "返回所有已启用的视频生成模型选项")
    @GetMapping("/generate/video-models")
    public Result<List<LlmModelOptionVO>> videoModels() {
        return Result.success(llmModelService.getEnabledByType("video").stream()
                .map(LlmModelOptionVO::from)
                .collect(java.util.stream.Collectors.toList()));
    }

    @Operation(summary = "查询当前用户积分余额", description = "返回当前登录用户的积分余额")
    @GetMapping("/points")
    public Result<Integer> points() {
        return Result.success(pointsService.getBalance(SecurityUtil.currentUserId()));
    }

    @Operation(summary = "查询当前用户积分明细", description = "分页返回当前登录用户的积分变动流水")
    @GetMapping("/points/log")
    public Result<Page<PointsLogVO>> pointsLog(@ParameterObject PointsLogPageQuery query) {
        query.setUserId(SecurityUtil.currentUserId());
        return Result.success(pointsService.pageLog(query));
    }

    @Operation(summary = "查询已启用的功能积分配置", description = "返回所有已启用功能的积分消耗配置列表")
    @GetMapping("/feature-points")
    public Result<List<FeaturePoints>> featurePoints() {
        return Result.success(featurePointsService.listEnabled());
    }
}
