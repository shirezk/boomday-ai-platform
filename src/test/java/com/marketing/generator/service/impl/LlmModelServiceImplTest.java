package com.marketing.generator.service.impl;

import com.baomidou.mybatisplus.core.conditions.Wrapper;
import com.marketing.generator.dto.LlmModelCreateDTO;
import com.marketing.generator.dto.LlmModelUpdateDTO;
import com.marketing.generator.entity.SysLlmModel;
import com.marketing.generator.mapper.SysLlmModelMapper;
import com.marketing.generator.service.LlmDispatchService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.math.BigDecimal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 管理后台模型配置：验证新增的能力字段（厂商/首帧/尾帧/镜头数/成本）能落库。
 */
class LlmModelServiceImplTest {

    private SysLlmModelMapper mapper;
    private LlmModelServiceImpl service;

    @BeforeEach
    void setUp() {
        mapper = mock(SysLlmModelMapper.class);
        service = new LlmModelServiceImpl(mapper, mock(LlmDispatchService.class));
    }

    @Test
    void create_persistsVideoCapabilityFields() {
        when(mapper.selectCount(any(Wrapper.class))).thenReturn(0L);
        doAnswer(inv -> {
            SysLlmModel model = inv.getArgument(0);
            model.setId(9L);
            return 1;
        }).when(mapper).insert(any(SysLlmModel.class));

        LlmModelCreateDTO dto = new LlmModelCreateDTO();
        dto.setCode("glm-image");
        dto.setName("GLM-Image");
        dto.setProvider("zhipu_video");
        dto.setVendorName("智谱");
        dto.setModelName("glm-image");
        dto.setModelType("image");
        dto.setVideoI2vSupported(1);
        dto.setVideoLastFrameSupported(0);
        dto.setVideoMaxShots(6);
        dto.setVideoCapabilitiesJson("{\"nativeAudio\":false}");
        dto.setPricePerSecond(new BigDecimal("0.0200"));

        assertEquals(9L, service.create(dto));

        ArgumentCaptor<SysLlmModel> captor = ArgumentCaptor.forClass(SysLlmModel.class);
        verify(mapper).insert(captor.capture());
        SysLlmModel saved = captor.getValue();
        assertEquals("智谱", saved.getVendorName());
        assertEquals(1, saved.getVideoI2vSupported());
        assertEquals(0, saved.getVideoLastFrameSupported());
        assertEquals(6, saved.getVideoMaxShots());
        assertEquals("{\"nativeAudio\":false}", saved.getVideoCapabilitiesJson());
        assertEquals(new BigDecimal("0.0200"), saved.getPricePerSecond());
    }

    @Test
    void update_persistsChangedCapabilityFields() {
        SysLlmModel existing = new SysLlmModel();
        existing.setId(3L);
        existing.setCode("cogvideo");
        existing.setName("CogVideoX-3");
        existing.setProvider("zhipu_video");
        existing.setModelName("cogvideox-3");
        existing.setModelType("video");
        when(mapper.selectById(3L)).thenReturn(existing);

        LlmModelUpdateDTO dto = new LlmModelUpdateDTO();
        dto.setVendorName("智谱AI");
        dto.setVideoI2vSupported(0);
        dto.setVideoLastFrameSupported(1);
        dto.setVideoMaxShots(8);
        dto.setVideoCapabilitiesJson("{\"nativeAudio\":true}");
        dto.setPricePerSecond(new BigDecimal("0.5"));

        service.update(3L, dto);

        ArgumentCaptor<SysLlmModel> captor = ArgumentCaptor.forClass(SysLlmModel.class);
        verify(mapper).updateById(captor.capture());
        SysLlmModel saved = captor.getValue();
        assertEquals("智谱AI", saved.getVendorName());
        assertEquals(0, saved.getVideoI2vSupported());
        assertEquals(1, saved.getVideoLastFrameSupported());
        assertEquals(8, saved.getVideoMaxShots());
        assertEquals("{\"nativeAudio\":true}", saved.getVideoCapabilitiesJson());
        assertEquals(new BigDecimal("0.5"), saved.getPricePerSecond());
    }
}
