package com.marketing.generator;

import com.marketing.generator.common.BusinessException;
import com.marketing.generator.dto.BatchGenerateResult;
import com.marketing.generator.dto.BrandSearchSource;
import com.marketing.generator.dto.GenerateRequest;
import com.marketing.generator.dto.GenerateResult;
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
import com.marketing.generator.service.UserLlmService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import java.util.List;
import java.util.concurrent.atomic.AtomicLong;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class GenerateFacadeTest {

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
    private com.marketing.generator.service.TaskRefundService taskRefundService;

    private GenerateFacade facade;

    @BeforeEach
    void setUp() {
        facade = new GenerateFacade(permissionMapping, permissionService, genTaskService,
                generationEngine, userLlmService, llmModelService, pointsService,
                imageDownloadService, featurePointsService, brandResearchService,
                experienceModeService, taskRefundService);

        when(permissionMapping.resolvePermission(anyString(), any(), any()))
                .thenReturn("user:marketing:test");
        when(permissionService.getPermissionCodesByUserId(anyLong()))
                .thenReturn(List.of("user:marketing:test"));
        when(llmModelService.getEnabledByCode(anyString())).thenReturn(new SysLlmModel());
        when(featurePointsService.isFeatureEnabled("marketing:generate")).thenReturn(true);
        when(featurePointsService.getCost("marketing:generate")).thenReturn(0);
        when(brandResearchService.enrich(any(GenerateRequest.class), anyLong()))
                .thenReturn(BrandResearchService.Research.EMPTY);
    }

    private GenerateRequest baseRequest(List<String> platforms) {
        GenerateRequest req = new GenerateRequest();
        req.setBrand("花西子");
        req.setPlatforms(platforms);
        req.setLlmModel("deepseek-v4-pro");
        return req;
    }

    @Test
    void generateBatch_allPlatformsSucceed() {
        AtomicLong seq = new AtomicLong(100);
        when(genTaskService.createTask(anyLong(), any())).thenAnswer(inv -> seq.incrementAndGet());
        GenerateResult ok = new GenerateResult();
        ok.setTaskId("1");
        ok.setContent("ok");
        when(generationEngine.generate(any(GenerateRequest.class), anyLong(), anyLong())).thenReturn(ok);

        BatchGenerateResult res = facade.generateBatch(baseRequest(List.of("小红书", "抖音")), 1L);

        assertEquals(2, res.getSuccesses().size());
        assertEquals(0, res.getFailures().size());
        assertEquals(2, res.getTaskIds().size());
        assertTrue(res.getSuccesses().containsKey("小红书"));
        assertTrue(res.getSuccesses().containsKey("抖音"));
        // 每个平台独立建任务
        verify(genTaskService, times(2)).createTask(eq(1L), any(GenerateRequest.class));
        // 透传给引擎的 req 必须带对应平台
        ArgumentCaptor<GenerateRequest> captor = ArgumentCaptor.forClass(GenerateRequest.class);
        verify(generationEngine, times(2)).generate(captor.capture(), eq(1L), anyLong());
        List<String> platformsPassed = captor.getAllValues().stream()
                .map(GenerateRequest::getPlatform).toList();
        assertTrue(platformsPassed.contains("小红书"));
        assertTrue(platformsPassed.contains("抖音"));
    }

    @Test
    void generateBatch_partialFailureDoesNotAbort() {
        when(genTaskService.createTask(anyLong(), any())).thenReturn(1L);
        when(generationEngine.generate(any(GenerateRequest.class), anyLong(), anyLong()))
                .thenAnswer(inv -> {
                    GenerateRequest r = inv.getArgument(0);
                    if ("抖音".equals(r.getPlatform())) {
                        throw new RuntimeException("engine boom");
                    }
                    GenerateResult res = new GenerateResult();
                    res.setTaskId("1");
                    return res;
                });

        BatchGenerateResult res = facade.generateBatch(baseRequest(List.of("小红书", "抖音")), 1L);

        assertEquals(1, res.getSuccesses().size());
        assertEquals(1, res.getFailures().size());
        assertTrue(res.getSuccesses().containsKey("小红书"));
        assertNotNull(res.getFailures().get("抖音"));
        // 失败平台也走过建任务（markFailed 记录失败）
        verify(genTaskService, times(2)).createTask(anyLong(), any(GenerateRequest.class));
    }

    @Test
    void generateBatch_emptyPlatformsThrows() {
        GenerateRequest req = baseRequest(List.of());
        BusinessException ex = assertThrows(BusinessException.class,
                () -> facade.generateBatch(req, 1L));
        assertEquals(400, ex.getCode());
    }

    @Test
    void generateBatch_blankPlatformsAreSkipped() {
        when(genTaskService.createTask(anyLong(), any())).thenReturn(1L);
        GenerateResult ok = new GenerateResult();
        ok.setTaskId("1");
        when(generationEngine.generate(any(GenerateRequest.class), anyLong(), anyLong())).thenReturn(ok);

        BatchGenerateResult res = facade.generateBatch(
                baseRequest(List.of("小红书", "  ", "抖音")), 1L);

        assertEquals(2, res.getTotal());
        assertTrue(res.getSuccesses().containsKey("小红书"));
        assertTrue(res.getSuccesses().containsKey("抖音"));
    }

    @Test
    void generate_injectsBrandSearchContextAndReturnsSources() {
        when(genTaskService.createTask(anyLong(), any())).thenReturn(1L);
        BrandSearchSource source = BrandSearchSource.builder()
                .title("花西子品牌介绍")
                .url("https://example.com/brand")
                .site("示例站点")
                .build();
        BrandResearchService.Research research = new BrandResearchService.Research(
                true, "【品牌联网信息】\n- 花西子专注东方彩妆", List.of(source));
        when(brandResearchService.enrich(any(GenerateRequest.class), anyLong()))
                .thenAnswer(inv -> {
                    GenerateRequest r = inv.getArgument(0);
                    r.setBrandContext("【品牌档案】\n品牌：花西子\n\n" + research.contextText());
                    return research;
                });
        GenerateResult engineResult = new GenerateResult();
        engineResult.setContent("文案");
        when(generationEngine.generate(any(GenerateRequest.class), anyLong(), anyLong()))
                .thenReturn(engineResult);

        GenerateRequest req = baseRequest(null);
        req.setPlatform("小红书");
        GenerateResult result = facade.generate(req, 1L);

        assertTrue(Boolean.TRUE.equals(result.getBrandSearchUsed()));
        assertEquals(1, result.getBrandSearchSources().size());
        assertEquals("花西子品牌介绍", result.getBrandSearchSources().get(0).getTitle());
        ArgumentCaptor<GenerateRequest> captor = ArgumentCaptor.forClass(GenerateRequest.class);
        verify(generationEngine).generate(captor.capture(), eq(1L), eq(1L));
        assertTrue(captor.getValue().getBrandContext().contains("品牌联网信息"));
        assertTrue(captor.getValue().getBrandContext().contains("品牌档案"));
    }

    @Test
    void generate_brandSearchDegraded_keepsGenerationResult() {
        when(genTaskService.createTask(anyLong(), any())).thenReturn(1L);
        GenerateResult engineResult = new GenerateResult();
        engineResult.setContent("文案");
        when(generationEngine.generate(any(GenerateRequest.class), anyLong(), anyLong()))
                .thenReturn(engineResult);

        GenerateRequest req = baseRequest(null);
        req.setPlatform("小红书");
        GenerateResult result = facade.generate(req, 1L);

        assertEquals("文案", result.getContent());
        assertNull(result.getBrandSearchUsed());
        assertNull(result.getBrandSearchSources());
    }

    @Test
    void generate_blankBrandDefaultsToGeneric() {
        when(genTaskService.createTask(anyLong(), any())).thenReturn(1L);
        when(generationEngine.generate(any(GenerateRequest.class), anyLong(), anyLong()))
                .thenReturn(new GenerateResult());

        GenerateRequest req = baseRequest(null);
        req.setBrand("  ");
        req.setPlatform("小红书");
        facade.generate(req, 1L);

        ArgumentCaptor<GenerateRequest> captor = ArgumentCaptor.forClass(GenerateRequest.class);
        verify(generationEngine).generate(captor.capture(), eq(1L), eq(1L));
        assertEquals("通用", captor.getValue().getBrand());
    }

    @Test
    void generate_countsTextCategoryForTextPlatform() {
        when(genTaskService.createTask(anyLong(), any())).thenReturn(1L);
        when(generationEngine.generate(any(GenerateRequest.class), anyLong(), anyLong()))
                .thenReturn(new GenerateResult());

        GenerateRequest req = baseRequest(null);
        req.setPlatform("小红书");
        facade.generate(req, 1L);

        verify(experienceModeService).checkAndCount(1L, ExperienceModeService.CATEGORY_TEXT);
    }

    @Test
    void generate_countsImageCategoryWhenWithImage() {
        when(genTaskService.createTask(anyLong(), any())).thenReturn(1L);
        when(generationEngine.generate(any(GenerateRequest.class), anyLong(), anyLong()))
                .thenReturn(new GenerateResult());

        GenerateRequest req = baseRequest(null);
        req.setPlatform("小红书");
        req.setWithImage(true);
        facade.generate(req, 1L);

        verify(experienceModeService).checkAndCount(1L, ExperienceModeService.CATEGORY_IMAGE);
    }

    @Test
    void generate_countsVideoCategoryWhenVideoModelPresent() {
        when(genTaskService.createTask(anyLong(), any())).thenReturn(1L);
        when(generationEngine.generate(any(GenerateRequest.class), anyLong(), anyLong()))
                .thenReturn(new GenerateResult());

        GenerateRequest req = baseRequest(null);
        req.setPlatform("抖音");
        req.setVideoModel("cogvideox");
        facade.generate(req, 1L);

        verify(experienceModeService).checkAndCount(1L, ExperienceModeService.CATEGORY_VIDEO);
    }
}
