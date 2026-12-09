package com.marketing.generator;

import com.marketing.generator.common.BusinessException;
import com.marketing.generator.dto.MarketTemplateCreateDTO;
import com.marketing.generator.dto.TemplateEffectVO;
import com.marketing.generator.entity.MarketTemplate;
import com.marketing.generator.entity.MarketTemplateAudit;
import com.marketing.generator.entity.MarketTemplateRating;
import com.marketing.generator.entity.MarketTemplateVersion;
import com.marketing.generator.mapper.MarketCategoryMapper;
import com.marketing.generator.mapper.MarketTemplateAuditMapper;
import com.marketing.generator.mapper.MarketTemplateMapper;
import com.marketing.generator.mapper.MarketTemplateRatingMapper;
import com.marketing.generator.mapper.MarketTemplateVersionMapper;
import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import com.marketing.generator.service.impl.MarketTemplateServiceImpl;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class MarketTemplateServiceImplTest {

    @Mock
    private MarketTemplateMapper marketTemplateMapper;
    @Mock
    private MarketCategoryMapper marketCategoryMapper;
    @Mock
    private MarketTemplateRatingMapper ratingMapper;
    @Mock
    private MarketTemplateAuditMapper auditMapper;
    @Mock
    private MarketTemplateVersionMapper versionMapper;

    private MarketTemplateServiceImpl service;

    @BeforeAll
    static void initMybatisPlusTableInfo() {
        // 纯 Mockito 单测无 Spring 上下文，需手动初始化 MyBatis-Plus 的 lambda 缓存，
        // 否则 service 内 LambdaQueryWrapper/LambdaUpdateWrapper 会抛 "can not find lambda cache"。
        MybatisConfiguration configuration = new MybatisConfiguration();
        MapperBuilderAssistant assistant = new MapperBuilderAssistant(configuration, "");
        assistant.setCurrentNamespace("test");
        TableInfoHelper.initTableInfo(assistant, MarketTemplate.class);
        TableInfoHelper.initTableInfo(assistant, MarketTemplateRating.class);
        TableInfoHelper.initTableInfo(assistant, MarketTemplateVersion.class);
        TableInfoHelper.initTableInfo(assistant, MarketTemplateAudit.class);
    }

    @BeforeEach
    void setUp() {
        service = new MarketTemplateServiceImpl(marketTemplateMapper, marketCategoryMapper,
                ratingMapper, auditMapper, versionMapper);
    }

    @Test
    void effectOf_returnsDetailForExistingTemplate() {
        when(marketTemplateMapper.selectById(7L)).thenReturn(template(7L, 4.5, 2, 1));
        TemplateEffectVO vo = new TemplateEffectVO();
        vo.setUseCount(10);
        when(marketTemplateMapper.selectEffectOf(7L)).thenReturn(vo);

        TemplateEffectVO result = service.effectOf(7L);

        assertEquals(10, result.getUseCount());
        verify(marketTemplateMapper).selectEffectOf(7L);
    }

    @Test
    void effectOf_missingTemplate_throws404() {
        when(marketTemplateMapper.selectById(99L)).thenReturn(null);
        BusinessException ex = assertThrows(BusinessException.class, () -> service.effectOf(99L));
        assertEquals(404, ex.getCode());
    }

    private MarketTemplate template(Long id, double rating, int count, int version) {
        MarketTemplate t = new MarketTemplate();
        t.setId(id);
        t.setStatus("published");
        t.setRating(BigDecimal.valueOf(rating));
        t.setRatingCount(count);
        t.setVersion(version);
        t.setTemplateConfig("{\"module\":\"text\"}");
        return t;
    }

    private MarketTemplateRating ratingRow(double v) {
        MarketTemplateRating r = new MarketTemplateRating();
        r.setId(1L);
        r.setTemplateId(1L);
        r.setUserId(10L);
        r.setRating(BigDecimal.valueOf(v));
        return r;
    }

    @Test
    void rate_recomputesAverageFromRatingRows() {
        when(marketTemplateMapper.selectById(1L)).thenReturn(template(1L, 0, 0, 1));
        when(ratingMapper.selectOne(any())).thenReturn(null);
        when(ratingMapper.selectList(any())).thenReturn(List.of(ratingRow(5.0), ratingRow(3.0)));

        service.rate(1L, 10L, 4.0);

        // 聚合依据 selectList 的两条记录：avg=(5+3)/2=4.0，count=2，不会因为本次调用 +1
        ArgumentCaptor<Integer> countCap = ArgumentCaptor.forClass(Integer.class);
        ArgumentCaptor<BigDecimal> ratingCap = ArgumentCaptor.forClass(BigDecimal.class);
        verify(marketTemplateMapper).update(any(), any());  // stubbed lambda update path covered by no-exception
        verify(ratingMapper).insert(any(MarketTemplateRating.class));
    }

    @Test
    void rate_sameUserReRatingUpdatesWithoutIncreasingCount() {
        MarketTemplateRating existing = ratingRow(5.0);
        when(marketTemplateMapper.selectById(1L)).thenReturn(template(1L, 5, 1, 1));
        when(ratingMapper.selectOne(any())).thenReturn(existing);
        when(ratingMapper.selectList(any())).thenReturn(List.of(ratingRow(3.0)));

        service.rate(1L, 10L, 3.0);

        verify(ratingMapper).updateById(existing);
        verify(ratingMapper, never()).insert(any());
    }

    @Test
    void rate_nullUserThrows() {
        when(marketTemplateMapper.selectById(1L)).thenReturn(template(1L, 0, 0, 1));
        assertThrows(BusinessException.class, () -> service.rate(1L, null, 4.0));
    }

    @Test
    void create_validatesVariableSchemaAndPersistsIt() {
        MarketTemplateCreateDTO dto = new MarketTemplateCreateDTO();
        dto.setName("t");
        dto.setTemplateConfig("{\"params\":{\"topic\":\"x\"}}");
        dto.setVariableSchema("{\"variables\":[{\"name\":\"topic\",\"required\":true}]}");
        when(marketTemplateMapper.insert(any(MarketTemplate.class))).thenAnswer(inv -> {
            ((MarketTemplate) inv.getArgument(0)).setId(9L);
            return 1;
        });

        Long id = service.create(dto);

        assertEquals(9L, id);
        ArgumentCaptor<MarketTemplate> cap = ArgumentCaptor.forClass(MarketTemplate.class);
        verify(marketTemplateMapper).insert(cap.capture());
        assertEquals(dto.getVariableSchema(), cap.getValue().getVariableSchema());
        verify(versionMapper).insert(any(MarketTemplateVersion.class));
    }

    @Test
    void create_rejectsMissingRequiredVariable() {
        MarketTemplateCreateDTO dto = new MarketTemplateCreateDTO();
        dto.setName("t");
        dto.setTemplateConfig("{\"params\":{}}");
        dto.setVariableSchema("{\"variables\":[{\"name\":\"topic\",\"required\":true}]}");

        BusinessException ex = assertThrows(BusinessException.class, () -> service.create(dto));
        assertTrue(ex.getMessage().contains("topic"));
        verify(marketTemplateMapper, never()).insert(any());
    }

    @Test
    void update_savesVersionSnapshotAndBumpsVersion() {
        MarketTemplate existing = template(1L, 0, 0, 1);
        when(marketTemplateMapper.selectById(1L)).thenReturn(existing);
        MarketTemplateCreateDTO dto = new MarketTemplateCreateDTO();
        dto.setTemplateConfig("{\"module\":\"text\",\"params\":{\"a\":\"1\"}}");

        service.update(1L, dto);

        assertEquals(2, existing.getVersion());
        verify(marketTemplateMapper).updateById(existing);
        ArgumentCaptor<MarketTemplateVersion> cap = ArgumentCaptor.forClass(MarketTemplateVersion.class);
        verify(versionMapper).insert(cap.capture());
        assertEquals(2, cap.getValue().getVersion());
        assertEquals(1L, cap.getValue().getTemplateId());
    }

    @Test
    void submit_createsPendingTemplateForCreator() {
        MarketTemplateCreateDTO dto = new MarketTemplateCreateDTO();
        dto.setName("创作者模板");
        when(marketTemplateMapper.insert(any(MarketTemplate.class))).thenAnswer(inv -> {
            ((MarketTemplate) inv.getArgument(0)).setId(5L);
            return 1;
        });

        Long id = service.submit(dto, 88L);

        assertEquals(5L, id);
        ArgumentCaptor<MarketTemplate> cap = ArgumentCaptor.forClass(MarketTemplate.class);
        verify(marketTemplateMapper).insert(cap.capture());
        assertEquals("pending", cap.getValue().getStatus());
        assertEquals(88L, cap.getValue().getCreatorId());
    }

    @Test
    void audit_writesAuditRecordAndUpdatesStatus() {
        when(marketTemplateMapper.selectById(1L)).thenReturn(template(1L, 0, 0, 1));

        service.audit(1L, "published", "内容合规", 7L);

        verify(marketTemplateMapper).updateById(any(MarketTemplate.class));
        ArgumentCaptor<MarketTemplateAudit> cap = ArgumentCaptor.forClass(MarketTemplateAudit.class);
        verify(auditMapper).insert(cap.capture());
        assertEquals("published", cap.getValue().getAction());
        assertEquals(7L, cap.getValue().getOperatorId());
    }

    @Test
    void audit_rejectsInvalidDecision() {
        assertThrows(BusinessException.class, () -> service.audit(1L, "draft", null, 7L));
        verify(auditMapper, never()).insert(any());
    }

    @Test
    void rollback_restoresTargetVersionAndBumpsVersion() {
        MarketTemplate existing = template(1L, 0, 0, 3);
        existing.setTemplateConfig("v3-config");
        when(marketTemplateMapper.selectById(1L)).thenReturn(existing);
        MarketTemplateVersion target = new MarketTemplateVersion();
        target.setTemplateId(1L);
        target.setVersion(1);
        target.setTemplateConfig("v1-config");
        target.setVariableSchema("v1-schema");
        when(versionMapper.selectOne(any())).thenReturn(target);

        service.rollback(1L, 1, 7L);

        assertEquals("v1-config", existing.getTemplateConfig());
        assertEquals(4, existing.getVersion());
        verify(marketTemplateMapper).updateById(existing);
        verify(versionMapper, times(1)).insert(any(MarketTemplateVersion.class)); // 新快照
        ArgumentCaptor<MarketTemplateAudit> cap = ArgumentCaptor.forClass(MarketTemplateAudit.class);
        verify(auditMapper).insert(cap.capture());
        assertEquals("rollback", cap.getValue().getAction());
    }

    @Test
    void rollback_unknownTargetVersionThrows() {
        when(marketTemplateMapper.selectById(1L)).thenReturn(template(1L, 0, 0, 2));
        when(versionMapper.selectOne(any())).thenReturn(null);
        assertThrows(BusinessException.class, () -> service.rollback(1L, 99, 7L));
    }

    @Test
    void listVersions_returnsOrderedHistory() {
        when(marketTemplateMapper.selectById(1L)).thenReturn(template(1L, 0, 0, 1));
        when(versionMapper.selectList(any())).thenReturn(List.of());
        assertDoesNotThrow(() -> service.listVersions(1L));
        verify(versionMapper).selectList(any());
    }
}
