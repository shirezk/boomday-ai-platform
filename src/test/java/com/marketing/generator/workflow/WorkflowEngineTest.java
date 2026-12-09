package com.marketing.generator.workflow;

import cn.hutool.json.JSONUtil;
import com.marketing.generator.entity.WorkflowRun;
import com.marketing.generator.entity.WorkflowStepRun;
import com.marketing.generator.mapper.WorkflowRunMapper;
import com.marketing.generator.mapper.WorkflowStepRunMapper;
import com.marketing.generator.service.ExperienceModeService;
import com.marketing.generator.service.FeaturePointsService;
import com.marketing.generator.service.GenTaskService;
import com.marketing.generator.service.MembershipBenefitService;
import com.marketing.generator.service.NotificationService;
import com.marketing.generator.service.PointsService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Executor;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class WorkflowEngineTest {

    private WorkflowRunMapper runMapper;
    private WorkflowStepRunMapper stepMapper;
    private PointsService pointsService;
    private GenTaskService genTaskService;
    private WorkflowArtifactService artifactService;
    private WorkflowEngine engine;
    private WorkflowRun run;
    private List<WorkflowStepRun> steps;

    @BeforeEach
    void setUp() {
        runMapper = mock(WorkflowRunMapper.class);
        stepMapper = mock(WorkflowStepRunMapper.class);
        pointsService = mock(PointsService.class);
        genTaskService = mock(GenTaskService.class);
        artifactService = mock(WorkflowArtifactService.class);
        WorkflowEventService eventService = mock(WorkflowEventService.class);
        FeaturePointsService featurePointsService = mock(FeaturePointsService.class);
        NotificationService notificationService = mock(NotificationService.class);
        WorkflowTemplateRegistry registry = mock(WorkflowTemplateRegistry.class);

        WorkflowDefinition definition = new WorkflowDefinition();
        definition.setCode("test_flow");
        definition.setName("测试工作流");
        WorkflowDefinition.StepDef first = new WorkflowDefinition.StepDef();
        first.setKey("first");
        first.setType("TEXT_GENERATE");
        first.setName("第一步");
        first.setFeatureCode("marketing:generate");
        first.setOutputs(List.of());
        WorkflowDefinition.StepDef second = new WorkflowDefinition.StepDef();
        second.setKey("second");
        second.setType("TEXT_GENERATE");
        second.setName("第二步");
        second.setDependsOn(List.of("first"));
        second.setFeatureCode("marketing:generate");
        second.setOutputs(List.of());
        definition.setSteps(List.of(first, second));
        when(registry.get("test_flow")).thenReturn(definition);

        when(featurePointsService.getCost(anyString())).thenReturn(2);
        when(featurePointsService.isFeatureEnabled(anyString())).thenReturn(true);
        when(pointsService.deductWithActual(anyLong(), anyInt(), anyLong(), anyString(), anyString(), anyString()))
                .thenReturn(2);
        when(genTaskService.createSubTask(anyLong(), anyString(), anyString(), anyString(),
                anyLong(), anyString(), any())).thenReturn(100L);
        when(artifactService.saveAll(anyLong(), anyLong(), anyList()))
                .thenReturn(List.<com.marketing.generator.entity.WorkflowArtifact>of());
        when(artifactService.list(anyLong()))
                .thenReturn(List.<com.marketing.generator.entity.WorkflowArtifact>of());

        run = new WorkflowRun();
        run.setId(1L);
        run.setRunNo("WF001");
        run.setUserId(1L);
        run.setWorkflowCode("test_flow");
        run.setTitle("测试工作流");
        run.setStatus("queued");
        run.setParentTaskId(10L);
        run.setEstimatedPoints(4);
        run.setActualPoints(0);
        run.setCancelRequested(0);
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("input", Map.of("topic", "测试"));
        payload.put("options", Map.of());
        run.setInputJson(JSONUtil.toJsonStr(payload));
        when(runMapper.selectById(1L)).thenReturn(run);

        steps = new ArrayList<>();
        steps.add(step("first", 1, "pending"));
        steps.add(step("second", 2, "pending"));
        when(stepMapper.selectList(any())).thenReturn(steps);

        WorkflowModelResolver modelResolver = mock(WorkflowModelResolver.class);
        when(modelResolver.available(anyString())).thenReturn(true);
        ExperienceModeService experienceModeService = mock(ExperienceModeService.class);
        MembershipBenefitService membershipBenefitService = mock(MembershipBenefitService.class);
        when(membershipBenefitService.isFeatureAvailable(anyLong(), anyString())).thenReturn(true);
        WorkflowQuoteService quoteService = new WorkflowQuoteService(featurePointsService, pointsService,
                modelResolver, membershipBenefitService);
        WorkflowStepHandler handler = new WorkflowStepHandler() {
            @Override
            public String type() {
                return "TEXT_GENERATE";
            }

            @Override
            public WorkflowStepResult execute(WorkflowStepContext context) {
                return WorkflowStepResult.of(Map.of("text", "ok"), List.of());
            }
        };
        Executor executor = Runnable::run;
        engine = new WorkflowEngine(registry, quoteService, eventService, artifactService,
                runMapper, stepMapper, genTaskService, pointsService, featurePointsService,
                notificationService, modelResolver, experienceModeService, membershipBenefitService,
                executor, List.of(handler));
    }

    @Test
    void shouldRunStepsAndMarkSuccess() {
        engine.execute(1L);

        ArgumentCaptor<WorkflowRun> runCaptor = ArgumentCaptor.forClass(WorkflowRun.class);
        verify(runMapper, atLeastOnce()).updateById(runCaptor.capture());
        assertTrue(runCaptor.getAllValues().stream()
                .anyMatch(update -> "success".equals(update.getStatus())));
        assertTrue(runCaptor.getAllValues().stream()
                .anyMatch(update -> update.getActualPoints() != null && update.getActualPoints() == 4));

        ArgumentCaptor<WorkflowStepRun> stepCaptor = ArgumentCaptor.forClass(WorkflowStepRun.class);
        verify(stepMapper, atLeastOnce()).updateById(stepCaptor.capture());
        assertEquals(2, stepCaptor.getAllValues().stream()
                .filter(update -> "success".equals(update.getStatus())).count());
        verify(pointsService, times(2)).deductWithActual(anyLong(), eq(2), anyLong(),
                anyString(), anyString(), anyString());
        verify(genTaskService, times(3)).markSuccess(anyLong(), any());
    }

    @Test
    void shouldSkipSuccessStepsOnResume() {
        steps.get(0).setStatus("success");
        steps.get(0).setPointsCost(2);
        run.setStatus("running");
        engine.execute(1L);

        verify(pointsService, times(1)).deductWithActual(anyLong(), eq(2), anyLong(),
                anyString(), anyString(), anyString());
        verify(stepMapper, times(2)).updateById(any());
    }

    private WorkflowStepRun step(String key, int seq, String status) {
        WorkflowStepRun step = new WorkflowStepRun();
        step.setId((long) seq);
        step.setRunId(1L);
        step.setStepKey(key);
        step.setStepType("TEXT_GENERATE");
        step.setName(key);
        step.setSeq(seq);
        step.setStatus(status);
        step.setOptional(0);
        step.setAttempts(0);
        step.setPointsCost(0);
        return step;
    }
}
