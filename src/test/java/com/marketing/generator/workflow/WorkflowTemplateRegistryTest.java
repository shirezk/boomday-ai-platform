package com.marketing.generator.workflow;

import cn.hutool.json.JSONUtil;
import com.marketing.generator.entity.WorkflowAgentTemplate;
import com.marketing.generator.entity.WorkflowAgentTemplateVersion;
import com.marketing.generator.mapper.WorkflowAgentTemplateMapper;
import com.marketing.generator.mapper.WorkflowAgentTemplateVersionMapper;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class WorkflowTemplateRegistryTest {

    @Test
    void shouldLoadBuiltInTemplatesWithoutDatabase() {
        WorkflowTemplateRegistry registry = new WorkflowTemplateRegistry();
        assertEquals(5, registry.list().size());
        assertEquals("published", registry.status("xhs_note_pack"));
        assertTrue(registry.visibleTo("xhs_note_pack", 1L, null, null));
    }

    @Test
    void shouldOverrideBuiltInWithPublishedDatabaseVersionAndApplyGray() {
        WorkflowAgentTemplateMapper templateMapper = mock(WorkflowAgentTemplateMapper.class);
        WorkflowAgentTemplateVersionMapper versionMapper = mock(WorkflowAgentTemplateVersionMapper.class);
        WorkflowAgentTemplate template = new WorkflowAgentTemplate();
        template.setId(10L);
        template.setCode("xhs_note_pack");
        template.setStatus("published");
        template.setPublishedVersion(2);
        template.setEnabled(1);
        template.setGrayJson("{\"userTail\":[\"1\"]}");
        template.setSortWeight(100);

        WorkflowDefinition definition = WorkflowTemplates.xhsNotePack();
        definition.setName("数据库定制版");
        WorkflowAgentTemplateVersion version = new WorkflowAgentTemplateVersion();
        version.setTemplateId(10L);
        version.setVersion(2);
        version.setDefinitionJson(JSONUtil.toJsonStr(definition));

        when(templateMapper.selectList(any())).thenReturn(List.of(template));
        when(versionMapper.selectOne(any())).thenReturn(version);

        WorkflowTemplateRegistry registry = new WorkflowTemplateRegistry();
        ReflectionTestUtils.setField(registry, "templateMapper", templateMapper);
        ReflectionTestUtils.setField(registry, "versionMapper", versionMapper);
        registry.reload();

        assertEquals(5, registry.list().size());
        assertEquals("数据库定制版", registry.get("xhs_note_pack").getName());
        assertEquals(2, registry.meta("xhs_note_pack").getVersion());
        assertTrue(registry.visibleTo("xhs_note_pack", 11L, null, null));
        assertFalse(registry.visibleTo("xhs_note_pack", 12L, null, null));
    }

    @Test
    void shouldHideOfflineDatabaseTemplate() {
        WorkflowAgentTemplateMapper templateMapper = mock(WorkflowAgentTemplateMapper.class);
        WorkflowAgentTemplateVersionMapper versionMapper = mock(WorkflowAgentTemplateVersionMapper.class);
        WorkflowAgentTemplate template = new WorkflowAgentTemplate();
        template.setId(20L);
        template.setCode("xhs_note_pack");
        template.setStatus("offline");
        template.setPublishedVersion(1);
        template.setEnabled(1);
        when(templateMapper.selectList(any())).thenReturn(List.of(template));

        WorkflowTemplateRegistry registry = new WorkflowTemplateRegistry();
        ReflectionTestUtils.setField(registry, "templateMapper", templateMapper);
        ReflectionTestUtils.setField(registry, "versionMapper", versionMapper);
        registry.reload();

        assertEquals(4, registry.list().size());
        assertNull(registry.get("xhs_note_pack"));
        assertEquals("offline", registry.status("xhs_note_pack"));
    }
}
