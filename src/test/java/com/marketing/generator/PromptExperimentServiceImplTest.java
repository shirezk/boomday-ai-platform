package com.marketing.generator;

import com.marketing.generator.entity.PromptExposure;
import com.marketing.generator.entity.PromptExperiment;
import com.marketing.generator.entity.PromptVariant;
import com.marketing.generator.mapper.PromptExposureMapper;
import com.marketing.generator.mapper.PromptExperimentMapper;
import com.marketing.generator.mapper.PromptVariantMapper;
import com.marketing.generator.service.impl.PromptExperimentServiceImpl;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class PromptExperimentServiceImplTest {

    @Mock
    private PromptExperimentMapper experimentMapper;
    @Mock
    private PromptVariantMapper variantMapper;
    @Mock
    private PromptExposureMapper exposureMapper;

    private PromptExperimentServiceImpl service;

    @BeforeEach
    void setUp() {
        service = new PromptExperimentServiceImpl(experimentMapper, variantMapper, exposureMapper);
    }

    @Test
    void apply_returnsBaseWhenNoExperiment() {
        when(experimentMapper.selectOne(any())).thenReturn(null);

        String result = service.apply("xhs_skill", "base", 10L, 100L);

        assertEquals("base", result);
        verify(exposureMapper, never()).insert(any(PromptExposure.class));
    }

    @Test
    void apply_usesVariantAndRecordsExposure() {
        PromptExperiment experiment = experiment();
        when(experimentMapper.selectOne(any())).thenReturn(experiment);
        when(variantMapper.selectList(any())).thenReturn(variants());

        String first = service.apply("xhs_skill", "base", 10L, 100L);
        String second = service.apply("xhs_skill", "base", 10L, 101L);

        assertEquals(first, second, "同一用户应稳定命中同一变体");
        verify(exposureMapper, times(2)).insert(any(PromptExposure.class));
    }

    @Test
    void preview_doesNotRecordExposure() {
        when(experimentMapper.selectOne(any())).thenReturn(experiment());
        when(variantMapper.selectList(any())).thenReturn(variants());

        String result = service.preview("xhs_skill", "base", 10L);

        org.junit.jupiter.api.Assertions.assertTrue(result.equals("variant-a") || result.equals("variant-b"));
        verify(exposureMapper, never()).insert(any(PromptExposure.class));
    }

    private PromptExperiment experiment() {
        PromptExperiment experiment = new PromptExperiment();
        experiment.setId(1L);
        experiment.setPromptCode("xhs_skill");
        experiment.setStatus("running");
        return experiment;
    }

    private List<PromptVariant> variants() {
        PromptVariant a = new PromptVariant();
        a.setId(11L);
        a.setExperimentId(1L);
        a.setVariantKey("A");
        a.setContent("variant-a");
        a.setWeight(50);
        PromptVariant b = new PromptVariant();
        b.setId(12L);
        b.setExperimentId(1L);
        b.setVariantKey("B");
        b.setContent("variant-b");
        b.setWeight(50);
        return List.of(a, b);
    }
}
