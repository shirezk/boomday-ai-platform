package com.marketing.generator.service;

import com.marketing.generator.dto.LlmModelOptionVO;

import java.util.List;

public interface UserLlmService {

    void assign(Long userId, List<Long> modelIds);

    List<Long> getAssignedModelIds(Long userId);

    List<LlmModelOptionVO> getAvailableModels(Long userId);

    /**
     * 按模型类型查询当前用户会员等级内可用的模型列表。
     *
     * @param userId    用户 ID
     * @param modelType 模型类型(text/tts/voice_clone/voice_design 等)
     * @return 可用模型选项列表
     */
    List<LlmModelOptionVO> getAvailableModelsByType(Long userId, String modelType);

    boolean hasModelAccess(Long userId, String modelCode);

    /**
     * 校验用户是否有权使用指定模型，权限不足时抛出业务异常。
     * 包含「模型已分配」与「会员等级支持该模型类型」双重校验。
     *
     * @throws com.marketing.generator.common.BusinessException 权限不足或模型不可用时抛出
     */
    void checkModelAccess(Long userId, String modelCode);
}
