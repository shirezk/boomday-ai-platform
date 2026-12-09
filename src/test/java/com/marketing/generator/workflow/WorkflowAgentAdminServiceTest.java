package com.marketing.generator.workflow;

import cn.hutool.json.JSONUtil;
import com.baomidou.mybatisplus.core.conditions.Wrapper;
import com.marketing.generator.common.BusinessException;
import com.marketing.generator.entity.WorkflowAgentTemplate;
import com.marketing.generator.entity.WorkflowAgentTemplateVersion;
import com.marketing.generator.mapper.WorkflowAgentTemplateMapper;
import com.marketing.generator.mapper.WorkflowAgentTemplateVersionMapper;
import com.marketing.generator.mapper.WorkflowRunMapper;
import com.marketing.generator.mapper.WorkflowStepRunMapper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class WorkflowAgentAdminServiceTest {

    @Mock
    private WorkflowAgentTemplateMapper templateMapper;
    @Mock
    private WorkflowAgentTemplateVersionMapper versionMapper;
    @Mock
    private WorkflowTemplateRegistry registry;
    @Mock
    private WorkflowRunMapper runMapper;
    @Mock
    private WorkflowStepRunMapper stepMapper;

    @InjectMocks
    private WorkflowAgentAdminService service;

    @Test
    void shouldCreateDraftFromBuiltInTemplate() {
        WorkflowAgentTemplate created = new WorkflowAgentTemplate();
        created.setId(1L);
        created.setCode("custom_flow");
        created.setName("自定义工作流");
        created.setStatus("draft");
        created.setPublishedVersion(0);
        created.setEnabled(1);
        when(templateMapper.selectOne(any(Wrapper.class))).thenReturn(null, created);
        when(templateMapper.insert(any(WorkflowAgentTemplate.class))).thenAnswer(invocation -> {
            WorkflowAgentTemplate entity = invocation.getArgument(0);
            entity.setId(1L);
            return 1;
        });
        WorkflowAgentTemplateVersion version = new WorkflowAgentTemplateVersion();
        version.setTemplateId(1L);
        version.setVersion(1);
        version.setStatus("draft");
        version.setDefinitionJson(JSONUtil.toJsonStr(WorkflowTemplates.xhsNotePack()));
        when(versionMapper.selectList(any(Wrapper.class))).thenReturn(List.of(version));

        WorkflowDtos.CreateTemplateRequest request = new WorkflowDtos.CreateTemplateRequest();
        request.setCode("custom_flow");
        request.setName("自定义工作流");
        request.setBaseCode("xhs_note_pack");
        WorkflowDtos.AdminTemplateDetailVO detail = service.create(request);

        assertNotNull(detail);
        assertEquals("custom_flow", detail.getTemplate().getCode());
        assertEquals("draft", detail.getTemplate().getStatus());
        verify(templateMapper).insert(any(WorkflowAgentTemplate.class));
    }

    @Test
    void shouldRejectInvalidCode() {
        WorkflowDtos.CreateTemplateRequest request = new WorkflowDtos.CreateTemplateRequest();
        request.setCode("Bad Code");
        request.setBaseCode("xhs_note_pack");
        BusinessException error = assertThrows(BusinessException.class, () -> service.create(request));
        assertEquals(400, error.getCode());
    }

    @Test
    void shouldRejectDuplicateCode() {
        WorkflowAgentTemplate exists = new WorkflowAgentTemplate();
        exists.setId(1L);
        exists.setCode("custom_flow");
        when(templateMapper.selectOne(any(Wrapper.class))).thenReturn(exists);

        WorkflowDtos.CreateTemplateRequest request = new WorkflowDtos.CreateTemplateRequest();
        request.setCode("custom_flow");
        request.setBaseCode("xhs_note_pack");
        BusinessException error = assertThrows(BusinessException.class, () -> service.create(request));
        assertEquals(400, error.getCode());
    }

    @Test
    void shouldRejectPublishWhenDefinitionHasNoSteps() {
        WorkflowAgentTemplate template = new WorkflowAgentTemplate();
        template.setId(1L);
        template.setCode("empty_flow");
        template.setStatus("draft");
        template.setPublishedVersion(0);
        when(templateMapper.selectOne(any(Wrapper.class))).thenReturn(template);

        WorkflowDefinition empty = new WorkflowDefinition();
        empty.setCode("empty_flow");
        WorkflowAgentTemplateVersion version = new WorkflowAgentTemplateVersion();
        version.setId(9L);
        version.setTemplateId(1L);
        version.setVersion(1);
        version.setDefinitionJson(JSONUtil.toJsonStr(empty));
        when(versionMapper.selectOne(any(Wrapper.class))).thenReturn(version);

        BusinessException error = assertThrows(BusinessException.class, () -> service.publish("empty_flow", 1));
        assertEquals(400, error.getCode());
        verify(versionMapper, never()).selectList(any(Wrapper.class));
    }

    @Test
    void shouldRejectInvalidGrayJson() {
        WorkflowAgentTemplate template = new WorkflowAgentTemplate();
        template.setId(1L);
        template.setCode("custom_flow");
        when(templateMapper.selectOne(any(Wrapper.class))).thenReturn(template);

        WorkflowDtos.GrayRequest request = new WorkflowDtos.GrayRequest();
        request.setGrayJson("{not-json");
        BusinessException error = assertThrows(BusinessException.class,
                () -> service.updateGray("custom_flow", request));
        assertEquals(400, error.getCode());
        verify(templateMapper, never()).updateById(any(WorkflowAgentTemplate.class));
    }
}
