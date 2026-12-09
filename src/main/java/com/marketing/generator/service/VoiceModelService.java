package com.marketing.generator.service;

import com.marketing.generator.dto.VoiceModelCreateDTO;
import com.marketing.generator.dto.VoiceModelUpdateDTO;
import com.marketing.generator.entity.VoiceModel;

import java.util.List;

public interface VoiceModelService {

    List<VoiceModel> listEnabled(String gender);

    List<VoiceModel> listAll();

    Long create(VoiceModelCreateDTO dto);

    void update(Long id, VoiceModelUpdateDTO dto);

    void delete(Long id);

    void toggleRecommend(Long id);
}
