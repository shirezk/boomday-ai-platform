package com.marketing.generator;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import com.marketing.generator.common.BusinessException;
import com.marketing.generator.dto.GenerateRequest;
import com.marketing.generator.dto.GenerateResult;
import com.marketing.generator.entity.GenTask;
import com.marketing.generator.entity.WorkflowTemplate;
import com.marketing.generator.mapper.GenTaskMapper;
import com.marketing.generator.mapper.WorkflowTemplateMapper;
import com.marketing.generator.service.GenerateFacade;
import com.marketing.generator.service.WorkflowTemplateService;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class WorkflowTemplateServiceTest {

    @Mock
    private WorkflowTemplateMapper workflowTemplateMapper;
    @Mock
    private GenTaskMapper genTaskMapper;
    @Mock
    private GenerateFacade generateFacade;
    @Mock
    private com.marketing.generator.workflow.WorkflowRunService workflowRunService;

    private WorkflowTemplateService service;

    @BeforeEach
    void setUp() {
        MapperBuilderAssistant assistant = new MapperBuilderAssistant(new MybatisConfiguration(), "");
        TableInfoHelper.initTableInfo(assistant, WorkflowTemplate.class);
        service = new WorkflowTemplateService(workflowTemplateMapper, genTaskMapper,
                generateFacade, workflowRunService);
    }

    private GenTask task(Long id, Long userId) {
        GenTask task = new GenTask();
        task.setId(id);
        task.setUserId(userId);
        task.setWorkspaceId(3L);
        task.setModule("marketing");
        task.setTaskType("content_generate");
        task.setPlatform("小红书");
        task.setBrand("花西子");
        task.setBrandId(7L);
        return task;
    }

    private WorkflowTemplate template(Long id, Long userId, String paramsJson) {
        WorkflowTemplate template = new WorkflowTemplate();
        template.setId(id);
        template.setUserId(userId);
        template.setStatus(1);
        template.setParamsJson(paramsJson);
        return template;
    }

    @Test
    void saveFromTask_copiesOriginalRequestJson() {
        GenTask task = task(5L, 10L);
        task.setRequestJson("{\"brand\":\"花西子\",\"platform\":\"小红书\"}");
        when(genTaskMapper.selectById(5L)).thenReturn(task);

        WorkflowTemplate saved = service.saveFromTask(10L, 5L, "我的工作流", "常用参数");

        assertEquals("我的工作流", saved.getName());
        assertEquals("常用参数", saved.getDescription());
        assertEquals(5L, saved.getSourceTaskId());
        assertEquals(7L, saved.getBrandId());
        assertEquals(3L, saved.getWorkspaceId());
        assertEquals("{\"brand\":\"花西子\",\"platform\":\"小红书\"}", saved.getParamsJson());
        assertEquals(1, saved.getStatus());
        verify(workflowTemplateMapper).insert(saved);
    }

    @Test
    void saveFromTask_buildsParamsWhenRequestJsonMissing() {
        GenTask task = task(5L, 10L);
        task.setRequestJson(null);
        when(genTaskMapper.selectById(5L)).thenReturn(task);

        WorkflowTemplate saved = service.saveFromTask(10L, 5L, null, null);

        assertEquals("花西子工作流", saved.getName());
        assertTrue(saved.getParamsJson().contains("花西子"));
        assertTrue(saved.getParamsJson().contains("小红书"));
        assertTrue(saved.getParamsJson().contains("marketing"));
    }

    @Test
    void saveFromTask_rejectsOtherUsersTask() {
        when(genTaskMapper.selectById(5L)).thenReturn(task(5L, 99L));

        assertThrows(BusinessException.class, () -> service.saveFromTask(10L, 5L, "x", null));
        verify(workflowTemplateMapper, never()).insert(any());
    }

    @Test
    void run_delegatesToGenerateWithoutRetryOfTaskId() {
        when(workflowTemplateMapper.selectById(8L)).thenReturn(template(8L, 10L,
                "{\"brand\":\"花西子\",\"platform\":\"小红书\",\"retryOfTaskId\":99}"));
        GenerateResult expected = GenerateResult.builder().content("ok").build();
        when(generateFacade.generate(any(), eq(10L))).thenReturn(expected);

        GenerateResult result = service.run(10L, 8L);

        assertSame(expected, result);
        ArgumentCaptor<GenerateRequest> captor = ArgumentCaptor.forClass(GenerateRequest.class);
        verify(generateFacade).generate(captor.capture(), eq(10L));
        assertEquals("花西子", captor.getValue().getBrand());
        assertEquals("小红书", captor.getValue().getPlatform());
        assertNull(captor.getValue().getRetryOfTaskId());
    }

    @Test
    void run_rejectsOtherUsersTemplate() {
        when(workflowTemplateMapper.selectById(8L)).thenReturn(template(8L, 99L, "{}"));

        assertThrows(BusinessException.class, () -> service.run(10L, 8L));
        verifyNoInteractions(generateFacade);
    }

    @Test
    void delete_removesOwnedTemplate() {
        WorkflowTemplate template = template(9L, 10L, "{}");
        when(workflowTemplateMapper.selectById(9L)).thenReturn(template);

        service.delete(10L, 9L);

        verify(workflowTemplateMapper).deleteById(9L);
    }

    @Test
    void delete_rejectsOtherUsersTemplate() {
        when(workflowTemplateMapper.selectById(9L)).thenReturn(template(9L, 99L, "{}"));

        assertThrows(BusinessException.class, () -> service.delete(10L, 9L));
        verify(workflowTemplateMapper, never()).deleteById(anyLong());
    }

    @Test
    void list_returnsCurrentUsersEnabledTemplates() {
        when(workflowTemplateMapper.selectList(any())).thenReturn(List.of(template(1L, 10L, "{}")));

        List<WorkflowTemplate> list = service.list(10L);

        assertEquals(1, list.size());
        verify(workflowTemplateMapper).selectList(any());
    }
}
