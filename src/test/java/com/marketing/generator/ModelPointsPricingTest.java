package com.marketing.generator;

import com.marketing.generator.dto.GenerateRequest;
import com.marketing.generator.dto.GenerateResult;
import com.marketing.generator.dto.ImageGenParams;
import com.marketing.generator.engine.GenerationEngine;
import com.marketing.generator.entity.SysLlmModel;
import com.marketing.generator.service.BrandResearchService;
import com.marketing.generator.service.ExperienceModeService;
import com.marketing.generator.service.FeaturePointsService;
import com.marketing.generator.service.GenTaskService;
import com.marketing.generator.service.GenerateFacade;
import com.marketing.generator.service.ImageDownloadService;
import com.marketing.generator.service.LlmModelService;
import com.marketing.generator.service.PermissionMapping;
import com.marketing.generator.service.PermissionService;
import com.marketing.generator.service.PointsService;
import com.marketing.generator.service.TaskRefundService;
import com.marketing.generator.service.UserLlmService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 模型级积分：文本/图片/视频优先按所选模型的 points_cost 计费，未配置时回退功能积分。
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class ModelPointsPricingTest {

    @Mock
    private PermissionMapping permissionMapping;
    @Mock
    private PermissionService permissionService;
    @Mock
    private GenTaskService genTaskService;
    @Mock
    private GenerationEngine generationEngine;
    @Mock
    private UserLlmService userLlmService;
    @Mock
    private LlmModelService llmModelService;
    @Mock
    private PointsService pointsService;
    @Mock
    private ImageDownloadService imageDownloadService;
    @Mock
    private FeaturePointsService featurePointsService;
    @Mock
    private BrandResearchService brandResearchService;
    @Mock
    private ExperienceModeService experienceModeService;
    @Mock
    private TaskRefundService taskRefundService;

    private GenerateFacade facade;

    @BeforeEach
    void setUp() {
        facade = new GenerateFacade(permissionMapping, permissionService, genTaskService,
                generationEngine, userLlmService, llmModelService, pointsService,
                imageDownloadService, featurePointsService, brandResearchService,
                experienceModeService, taskRefundService);

        when(permissionMapping.resolvePermission(anyString(), any(), any())).thenReturn("user:marketing:test");
        when(permissionService.getPermissionCodesByUserId(anyLong())).thenReturn(List.of("user:marketing:test"));
        when(genTaskService.createTask(anyLong(), any())).thenReturn(1L);
        when(generationEngine.generate(any(GenerateRequest.class), anyLong(), anyLong())).thenReturn(new GenerateResult());
        when(brandResearchService.enrich(any(GenerateRequest.class), anyLong()))
                .thenReturn(BrandResearchService.Research.EMPTY);
    }

    @Test
    void textGenerationUsesModelPoints() {
        SysLlmModel model = new SysLlmModel();
        model.setPointsCost(4);
        when(llmModelService.getEnabledByCode("deepseek-v4-pro")).thenReturn(model);
        when(featurePointsService.isFeatureEnabled("marketing:generate")).thenReturn(true);
        when(featurePointsService.getCost("marketing:generate")).thenReturn(2);

        GenerateRequest req = new GenerateRequest();
        req.setPlatform("小红书");
        req.setLlmModel("deepseek-v4-pro");
        facade.generate(req, 1L);

        verify(pointsService).deduct(eq(1L), eq(4), eq(1L), eq("marketing:generate"),
                anyString(), eq("marketing"));
    }

    @Test
    void imageGenerationUsesModelPointsTimesCount() {
        SysLlmModel imageModel = new SysLlmModel();
        imageModel.setPointsCost(12);
        when(llmModelService.getEnabledByModelName("image-01")).thenReturn(imageModel);
        when(featurePointsService.isFeatureEnabled("image:generate")).thenReturn(true);
        when(featurePointsService.getCost("image:generate")).thenReturn(10);

        GenerateRequest req = new GenerateRequest();
        req.setPlatform("AI图片生成");
        req.setWithImage(true);
        ImageGenParams params = new ImageGenParams();
        params.setModel("image-01");
        params.setN(2);
        req.setImageParams(params);
        facade.generate(req, 1L);

        verify(pointsService).deduct(eq(1L), eq(24), eq(1L), eq("image:generate"),
                contains("x2"), eq("marketing"));
    }

    @Test
    void videoGenerationUsesModelPoints() {
        SysLlmModel videoModel = new SysLlmModel();
        videoModel.setName("MiniMax H3 视频模型");
        videoModel.setPointsCost(150);
        when(llmModelService.getEnabledByModelName("MiniMax-H3")).thenReturn(videoModel);
        when(featurePointsService.isFeatureEnabled("video:generate")).thenReturn(true);
        when(featurePointsService.getCost("video:generate")).thenReturn(120);

        GenerateRequest req = new GenerateRequest();
        req.setPlatform("AI视频生成");
        req.setVideoModel("MiniMax-H3");
        facade.generate(req, 1L);

        verify(pointsService).deduct(eq(1L), eq(150), eq(1L), eq("video:generate"),
                anyString(), eq("marketing"));
    }

    @Test
    void textGenerationFallsBackToFeaturePointsWhenModelCostMissing() {
        SysLlmModel model = new SysLlmModel();
        when(llmModelService.getEnabledByCode("deepseek-v4-pro")).thenReturn(model);
        when(featurePointsService.isFeatureEnabled("marketing:generate")).thenReturn(true);
        when(featurePointsService.getCost("marketing:generate")).thenReturn(2);

        GenerateRequest req = new GenerateRequest();
        req.setPlatform("小红书");
        req.setLlmModel("deepseek-v4-pro");
        facade.generate(req, 1L);

        verify(pointsService).deduct(eq(1L), eq(2), eq(1L), eq("marketing:generate"),
                anyString(), eq("marketing"));
    }
}
