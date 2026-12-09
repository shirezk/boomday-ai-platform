package com.marketing.generator.service;

import com.marketing.generator.dto.PromptExperimentDTO;
import com.marketing.generator.entity.PromptExperiment;
import com.marketing.generator.entity.PromptVariant;

import java.util.List;
import java.util.Map;

/**
 * 提示词 A/B 实验：按 promptCode 选择运行中的实验变体，并记录曝光。
 */
public interface PromptExperimentService {

    List<PromptExperiment> list(String promptCode);

    List<PromptVariant> variants(Long experimentId);

    PromptExperiment create(PromptExperimentDTO dto);

    void updateStatus(Long id, String status);

    Map<String, Long> exposureStats(Long experimentId);

    /**
     * 若该 promptCode 有运行中的实验，则返回变体内容；否则返回 baseContent。
     * 同一 userId 稳定命中同一变体，便于归因。
     */
    String apply(String promptCode, String baseContent, Long userId, Long genTaskId);

    /**
     * 选择变体但不记录曝光（用于配置预览）。
     */
    String preview(String promptCode, String baseContent, Long userId);
}
