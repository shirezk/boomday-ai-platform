package com.marketing.generator.controller.user;

import com.marketing.generator.common.BusinessException;
import com.marketing.generator.common.Result;
import com.marketing.generator.common.SecurityUtil;
import com.marketing.generator.dto.AdAgentRequest;
import com.marketing.generator.dto.AdAgentResultVO;
import com.marketing.generator.dto.EcommerceVideoRequest;
import com.marketing.generator.dto.EcommerceVideoResultVO;
import com.marketing.generator.dto.VideoPromptRequest;
import com.marketing.generator.dto.VideoPromptResultVO;
import com.marketing.generator.dto.ViralVideoRequest;
import com.marketing.generator.dto.ViralVideoResultVO;
import com.marketing.generator.service.AdCreativeAgentService;
import com.marketing.generator.service.EcommerceVideoService;
import com.marketing.generator.service.FeaturePointsService;
import com.marketing.generator.service.MembershipBenefitService;
import com.marketing.generator.service.PointsService;
import com.marketing.generator.service.VideoPromptService;
import com.marketing.generator.service.ViralVideoService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.extern.slf4j.Slf4j;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.HashMap;
import java.util.Map;

@Slf4j
@Tag(name = "AI视频创作助手")
@SecurityRequirement(name = "Bearer JWT")
@RestController
@RequestMapping("/api/video")
public class VideoPromptController {

    private static final String MODULE = "video_prompt";

    private final VideoPromptService videoPromptService;
    private final EcommerceVideoService ecommerceVideoService;
    private final ViralVideoService viralVideoService;
    private final AdCreativeAgentService adCreativeAgentService;
    private final PointsService pointsService;
    private final FeaturePointsService featurePointsService;
    private final MembershipBenefitService membershipBenefitService;

    public VideoPromptController(VideoPromptService videoPromptService,
                                 EcommerceVideoService ecommerceVideoService,
                                 ViralVideoService viralVideoService,
                                 AdCreativeAgentService adCreativeAgentService,
                                 PointsService pointsService,
                                 FeaturePointsService featurePointsService,
                                 MembershipBenefitService membershipBenefitService) {
        this.videoPromptService = videoPromptService;
        this.ecommerceVideoService = ecommerceVideoService;
        this.viralVideoService = viralVideoService;
        this.adCreativeAgentService = adCreativeAgentService;
        this.pointsService = pointsService;
        this.featurePointsService = featurePointsService;
        this.membershipBenefitService = membershipBenefitService;
    }

    @Operation(summary = "视频提示词优化", description = "基于 dream-video-prompt-generator 公式(主体+运动+场景+镜头语言+光影+氛围)生成中英文双版提示词")
    @PostMapping("/optimize-prompt")
    public Result<VideoPromptResultVO> optimizePrompt(@RequestBody VideoPromptRequest req) {
        Long userId = requireUserId();
        if (req.getPrompt() == null || req.getPrompt().isBlank()) {
            throw new BusinessException(400, "prompt 不能为空");
        }

        String featureCode = "video_prompt_optimize";
        // 付费功能统一校验会员权益，避免只扣积分不校验权限
        membershipBenefitService.requireFeature(userId, featureCode);
        int cost = featurePointsService.getCost(featureCode);
        pointsService.deduct(userId, cost, null, null,
                "视频提示词优化: " + truncate(req.getPrompt(), 50), MODULE);

        VideoPromptResultVO vo = videoPromptService.optimizePrompt(req);
        return Result.success(vo);
    }

    @Operation(summary = "电商视频脚本生成", description = "基于 ecommerce-video-marketing 的6阶段流程与黄金叙事结构(痛点切入→产品展示→痛点解决)生成完整营销视频脚本")
    @PostMapping("/ecommerce/script")
    public Result<EcommerceVideoResultVO> generateEcommerceScript(@RequestBody EcommerceVideoRequest req) {
        Long userId = requireUserId();
        if (req.getProductName() == null || req.getProductName().isBlank()) {
            throw new BusinessException(400, "商品名称不能为空");
        }

        String featureCode = "video_ecommerce_script";
        // 付费功能统一校验会员权益
        membershipBenefitService.requireFeature(userId, featureCode);
        int cost = featurePointsService.getCost(featureCode);
        pointsService.deduct(userId, cost, null, null,
                "电商视频脚本: " + req.getProductName(), MODULE);

        EcommerceVideoResultVO vo = ecommerceVideoService.generateScript(req);
        return Result.success(vo);
    }

    @Operation(summary = "爆款视频拆解与创作", description = "基于 viral-video-copywriting 五步法，拆解对标视频爆款方法论(钩子/结构/风格/节奏/要素)并创作2-3版原创文案")
    @PostMapping("/viral-analyze")
    public Result<ViralVideoResultVO> analyzeViralAndCreate(@RequestBody ViralVideoRequest req) {
        Long userId = requireUserId();
        if (req.getReferenceText() == null || req.getReferenceText().isBlank()) {
            throw new BusinessException(400, "对标视频文案不能为空");
        }

        String featureCode = "video_viral_analyze";
        // 付费功能统一校验会员权益
        membershipBenefitService.requireFeature(userId, featureCode);
        int cost = featurePointsService.getCost(featureCode);
        pointsService.deduct(userId, cost, null, null,
                "爆款视频拆解: " + truncate(req.getUserTopic(), 50), MODULE);

        ViralVideoResultVO vo = viralVideoService.analyzeAndCreate(req);
        return Result.success(vo);
    }

    @Operation(summary = "广告素材生成Agent(异步)", description = "提交产品brief后立即返回taskId，Agent在后台编排完成需求理解→创意策略→广告文案→脚本分镜→投放建议，前端凭taskId轮询任务详情获取结果")
    @PostMapping("/ad-agent")
    public Result<Map<String, Object>> runAdAgent(@RequestBody AdAgentRequest req) {
        Long userId = requireUserId();
        if (req.getProductName() == null || req.getProductName().isBlank()) {
            throw new BusinessException(400, "产品名称不能为空");
        }

        String featureCode = "video_ad_agent";
        // 付费功能统一校验会员权益
        membershipBenefitService.requireFeature(userId, featureCode);
        int cost = featurePointsService.getCost(featureCode);
        pointsService.deduct(userId, cost, null, null,
                "广告素材Agent: " + req.getProductName(), MODULE);

        Long taskId = adCreativeAgentService.submit(req, userId);
        Map<String, Object> data = new HashMap<>();
        data.put("taskId", taskId);
        return Result.success(data);
    }

    private Long requireUserId() {
        Long userId = SecurityUtil.currentUserId();
        if (userId == null) {
            throw new BusinessException(401, "请先登录");
        }
        return userId;
    }

    private String truncate(String s, int max) {
        if (s == null) return "";
        return s.length() > max ? s.substring(0, max) + "..." : s;
    }
}
