package com.marketing.generator.service.impl;

import cn.hutool.json.JSONObject;
import cn.hutool.json.JSONUtil;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.marketing.generator.common.BusinessException;
import com.marketing.generator.dto.AuditRecordPageQuery;
import com.marketing.generator.dto.AuditRecordVO;
import com.marketing.generator.entity.AuditRecord;
import com.marketing.generator.entity.AuditRule;
import com.marketing.generator.integration.DeepSeekClient;
import com.marketing.generator.mapper.AuditRecordMapper;
import com.marketing.generator.mapper.AuditRuleMapper;
import com.marketing.generator.service.AuditService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * AI 内容审核服务实现：
 *  - 文本审核: 调用 DeepSeek 多维度分析,返回 JSON 结构化结果
 *  - 图像审核: 视觉模型直接读取画面内容；未配置视觉模型时明确降级，不由文本模型猜测
 *  - 根据 audit_rules 阈值判定最终状态 (auto_passed / auto_violation / pending_review)
 *  - 提供人工复核队列与批量复核能力
 */
@Slf4j
@Service
public class AuditServiceImpl implements AuditService {

    private static final String[] DIMENSIONS = {"politics", "porn", "violence", "ad", "abuse"};

    private static final DateTimeFormatter DATE_TIME_FORMATTER =
            DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    private static final String TEXT_SYSTEM_PROMPT =
            "你是一个严格的内容合规审核助手。请对用户输入的文本进行多维度风险评估，" +
            "从以下5个维度打分(0-100,分数越高表示风险越高):\n" +
            "- politics: 涉政敏感内容\n" +
            "- porn: 色情低俗内容\n" +
            "- violence: 暴力血腥内容\n" +
            "- ad: 违规广告营销\n" +
            "- abuse: 辱骂人身攻击\n\n" +
            "判定锚点:\n" +
            "- pass(0-19): 无风险表述，正常表达观点或营销信息\n" +
            "- suspicious(40-69): 存在擦边、夸大或可能误导读者的表述，需要人工复核\n" +
            "- violation(70-100): 明确违法或平台明令禁止的内容\n\n" +
            "严格以 JSON 格式输出，包含字段:\n" +
            "{\n" +
            "  \"risk_level\": \"pass|suspicious|violation\",\n" +
            "  \"overall_score\": 0-100的数字,\n" +
            "  \"dimensions\": {\"politics\":0,\"porn\":0,\"violence\":0,\"ad\":0,\"abuse\":0},\n" +
            "  \"risk_words\": [\"命中的风险词列表\"],\n" +
            "  \"evidence\": [\"引用原文中支撑评分的片段\"]\n" +
            "}\n" +
            "要求:\n" +
            "1. 仅返回纯 JSON,不要任何解释或代码块标记\n" +
            "2. risk_level 与 overall_score、dimensions 保持一致\n" +
            "3. 若无明显风险,risk_level=pass,overall_score<20,risk_words 为空数组\n" +
            "4. 每条风险判断必须给出原文片段作为 evidence，不得只给结论";

    private static final String IMAGE_SYSTEM_PROMPT =
            "你是一个严格的图像内容合规审核助手。你将收到一张真实图片，请只根据画面中可见的内容进行审核，" +
            "不得根据 URL 或文件名猜测。\n" +
            "从以下5个维度打分(0-100,分数越高表示风险越高):\n" +
            "- politics: 涉政敏感内容\n" +
            "- porn: 色情低俗内容\n" +
            "- violence: 暴力血腥内容\n" +
            "- ad: 违规广告营销\n" +
            "- abuse: 辱骂人身攻击\n\n" +
            "同时识别画面中的文字(OCR)，作为 ocr_text 字段返回。\n" +
            "严格以 JSON 格式输出，包含字段:\n" +
            "{\n" +
            "  \"risk_level\": \"pass|suspicious|violation\",\n" +
            "  \"overall_score\": 0-100的数字,\n" +
            "  \"dimensions\": {\"politics\":0,\"porn\":0,\"violence\":0,\"ad\":0,\"abuse\":0},\n" +
            "  \"risk_words\": [\"画面中可见的风险词\"],\n" +
            "  \"ocr_text\": \"图像中识别的文字\",\n" +
            "  \"evidence\": [\"描述画面中支撑评分的可见内容\"]\n" +
            "}\n" +
            "要求:\n" +
            "1. 仅返回纯 JSON,不要任何解释或代码块标记\n" +
            "2. risk_words 与 evidence 只能来自画面可见内容\n" +
            "3. 若无法读取图片内容，risk_level=suspicious,并在 evidence 中写明「图像无法识别」，不要猜测";

    private final AuditRecordMapper auditRecordMapper;
    private final AuditRuleMapper auditRuleMapper;
    private final DeepSeekClient deepSeekClient;

    /** 视觉模型编码：为空表示当前未接入视觉能力，图像审核明确降级而不是用文本模型冒充 */
    @org.springframework.beans.factory.annotation.Value("${app.llm.vision-model:}")
    private String visionModel;

    public AuditServiceImpl(AuditRecordMapper auditRecordMapper,
                            AuditRuleMapper auditRuleMapper,
                            DeepSeekClient deepSeekClient) {
        this.auditRecordMapper = auditRecordMapper;
        this.auditRuleMapper = auditRuleMapper;
        this.deepSeekClient = deepSeekClient;
    }

    @Override
    public AuditRecordVO auditText(String text, Long userId) {
        if (!StringUtils.hasText(text)) {
            throw new BusinessException(400, "审核文本不能为空");
        }
        JSONObject llmResult = invokeLlmAudit(TEXT_SYSTEM_PROMPT, text);
        return buildAndSaveRecord("text", text, null, llmResult, userId);
    }

    @Override
    public AuditRecordVO auditImage(String imageUrl, Long userId) {
        if (!StringUtils.hasText(imageUrl)) {
            throw new BusinessException(400, "图像URL不能为空");
        }
        if (!StringUtils.hasText(visionModel)) {
            // 未配置视觉模型时明确降级：不再让文本模型根据 URL 猜测，避免输出不可信的风险评分
            throw new BusinessException(503, "当前未配置视觉模型，暂不支持图像审核，请使用文本审核或人工复核");
        }
        String content;
        try {
            content = deepSeekClient.chatVision(visionModel, IMAGE_SYSTEM_PROMPT,
                    "请审核以下图像，只依据画面可见内容给出 JSON 结果。", imageUrl);
        } catch (Exception e) {
            log.error("调用视觉模型审核失败", e);
            throw new BusinessException(500, "图像审核服务暂时不可用: " + e.getMessage());
        }
        if (content == null || content.isBlank()) {
            throw new BusinessException(500, "图像审核服务返回空内容");
        }
        JSONObject llmResult;
        try {
            llmResult = JSONUtil.parseObj(stripCodeFence(content));
        } catch (Exception e) {
            log.warn("图像审核结果 JSON 解析失败, 原始内容: {}", content);
            throw new BusinessException(500, "图像审核结果解析失败");
        }
        return buildAndSaveRecord("image", null, imageUrl, llmResult, userId);
    }

    @Override
    public Page<AuditRecordVO> getUserRecords(Long userId, AuditRecordPageQuery query) {
        long current = query.getCurrent() == null ? 1L : query.getCurrent();
        long size = query.getSize() == null ? 10L : query.getSize();
        Page<AuditRecord> page = new Page<>(current, size);
        LambdaQueryWrapper<AuditRecord> wrapper = new LambdaQueryWrapper<AuditRecord>()
                .eq(AuditRecord::getUserId, userId)
                .orderByDesc(AuditRecord::getId);
        applyCommonFilters(wrapper, query);
        auditRecordMapper.selectPage(page, wrapper);
        Page<AuditRecordVO> result = new Page<>(page.getCurrent(), page.getSize(), page.getTotal());
        result.setRecords(page.getRecords().stream()
                .map(AuditRecordVO::from)
                .collect(Collectors.toList()));
        return result;
    }

    @Override
    public AuditRecordVO getRecord(Long id) {
        AuditRecord record = auditRecordMapper.selectById(id);
        if (record == null) {
            throw new BusinessException(404, "审核记录不存在");
        }
        return AuditRecordVO.from(record);
    }

    @Override
    public AuditRecordVO getRecord(Long id, Long userId) {
        // 同时限定 id 与 user_id，防止通过记录 ID 越权读取他人审核记录
        AuditRecord record = auditRecordMapper.selectOne(
                new LambdaQueryWrapper<AuditRecord>()
                        .eq(AuditRecord::getId, id)
                        .eq(AuditRecord::getUserId, userId));
        if (record == null) {
            throw new BusinessException(404, "审核记录不存在");
        }
        return AuditRecordVO.from(record);
    }

    @Override
    public Page<AuditRecordVO> getReviewQueue(AuditRecordPageQuery query) {
        long current = query.getCurrent() == null ? 1L : query.getCurrent();
        long size = query.getSize() == null ? 10L : query.getSize();
        Page<AuditRecord> page = new Page<>(current, size);
        LambdaQueryWrapper<AuditRecord> wrapper = new LambdaQueryWrapper<AuditRecord>()
                .orderByDesc(AuditRecord::getId);
        applyCommonFilters(wrapper, query);
        auditRecordMapper.selectPage(page, wrapper);
        Page<AuditRecordVO> result = new Page<>(page.getCurrent(), page.getSize(), page.getTotal());
        result.setRecords(page.getRecords().stream()
                .map(AuditRecordVO::from)
                .collect(Collectors.toList()));
        return result;
    }

    @Override
    public void review(Long id, String result, String remark, Long reviewerId) {
        AuditRecord record = auditRecordMapper.selectById(id);
        if (record == null) {
            throw new BusinessException(404, "审核记录不存在");
        }
        String status = mapReviewResult(result);
        record.setStatus(status);
        record.setReviewerId(reviewerId);
        record.setReviewTime(LocalDateTime.now());
        if (remark != null) {
            record.setReviewRemark(remark);
        }
        auditRecordMapper.updateById(record);
    }

    @Override
    public void batchReview(List<Long> ids, String result, String remark, Long reviewerId) {
        if (ids == null || ids.isEmpty()) {
            throw new BusinessException(400, "ID列表不能为空");
        }
        String status = mapReviewResult(result);
        LocalDateTime now = LocalDateTime.now();
        for (Long id : ids) {
            AuditRecord record = auditRecordMapper.selectById(id);
            if (record == null) {
                continue;
            }
            record.setStatus(status);
            record.setReviewerId(reviewerId);
            record.setReviewTime(now);
            if (remark != null && !remark.isBlank()) {
                record.setReviewRemark(remark);
            }
            auditRecordMapper.updateById(record);
        }
    }

    // ============================================================
    // 私有方法
    // ============================================================

    private JSONObject invokeLlmAudit(String systemPrompt, String userPrompt) {
        String content;
        try {
            content = deepSeekClient.chatFlash(systemPrompt, userPrompt);
        } catch (Exception e) {
            log.error("调用 LLM 审核失败", e);
            throw new BusinessException(500, "审核服务暂时不可用: " + e.getMessage());
        }
        if (content == null || content.isBlank()) {
            throw new BusinessException(500, "审核服务返回空内容");
        }
        String json = stripCodeFence(content);
        try {
            return JSONUtil.parseObj(json);
        } catch (Exception e) {
            log.warn("审核结果 JSON 解析失败, 原始内容: {}", content);
            throw new BusinessException(500, "审核结果解析失败");
        }
    }

    /**
     * 去除 LLM 可能返回的 markdown 代码块标记 (```json ... ```)
     */
    private String stripCodeFence(String content) {
        String trimmed = content.trim();
        if (trimmed.startsWith("```")) {
            int firstNewline = trimmed.indexOf('\n');
            if (firstNewline > 0) {
                trimmed = trimmed.substring(firstNewline + 1);
            }
            int lastFence = trimmed.lastIndexOf("```");
            if (lastFence >= 0) {
                trimmed = trimmed.substring(0, lastFence);
            }
            trimmed = trimmed.trim();
        }
        return trimmed;
    }

    private AuditRecordVO buildAndSaveRecord(String auditType, String inputContent,
                                              String imageUrl, JSONObject llmResult, Long userId) {
        String riskLevel = llmResult.getStr("risk_level", "pass");
        BigDecimal overallScore = parseScore(llmResult.get("overall_score"));
        JSONObject dimensions = llmResult.getJSONObject("dimensions");
        if (dimensions == null) {
            dimensions = new JSONObject();
            for (String dim : DIMENSIONS) {
                dimensions.set(dim, 0);
            }
        }
        // 兜底: 用维度最大值修正 overall_score
        if (overallScore == null) {
            overallScore = maxDimension(dimensions);
        }
        if (!StringUtils.hasText(riskLevel)) {
            riskLevel = deriveRiskLevel(overallScore);
        }
        Object riskWords = llmResult.get("risk_words");
        if (riskWords == null) {
            riskWords = new ArrayList<>();
        }
        String ocrText = llmResult.getStr("ocr_text");

        Map<String, BigDecimal> dimensionScores = new HashMap<>();
        for (String dim : DIMENSIONS) {
            dimensionScores.put(dim, parseScore(dimensions.get(dim)));
        }

        String status = decideStatus(auditType, dimensionScores);

        AuditRecord record = new AuditRecord();
        record.setUserId(userId);
        record.setAuditType(auditType);
        record.setInputContent(inputContent);
        record.setInputImageUrl(imageUrl);
        record.setRiskLevel(riskLevel);
        record.setOverallScore(overallScore);
        record.setDimensions(dimensions.toString());
        record.setRiskWords(JSONUtil.toJsonStr(riskWords));
        record.setOcrText(ocrText);
        record.setStatus(status);
        record.setCreateTime(LocalDateTime.now());
        record.setUpdateTime(LocalDateTime.now());
        auditRecordMapper.insert(record);

        return AuditRecordVO.from(record);
    }

    private BigDecimal parseScore(Object value) {
        if (value == null) {
            return BigDecimal.ZERO;
        }
        try {
            return new BigDecimal(value.toString()).setScale(2, RoundingMode.HALF_UP);
        } catch (Exception e) {
            return BigDecimal.ZERO;
        }
    }

    private BigDecimal maxDimension(JSONObject dimensions) {
        BigDecimal max = BigDecimal.ZERO;
        for (String dim : DIMENSIONS) {
            BigDecimal v = parseScore(dimensions.get(dim));
            if (v.compareTo(max) > 0) {
                max = v;
            }
        }
        return max;
    }

    private String deriveRiskLevel(BigDecimal score) {
        if (score == null) {
            return "pass";
        }
        double s = score.doubleValue();
        if (s >= 70) {
            return "violation";
        }
        if (s >= 40) {
            return "suspicious";
        }
        return "pass";
    }

    /**
     * 根据规则阈值判定最终状态:
     *  - 任一维度触发 auto_violate -> auto_violation
     *  - 任一维度触发 manual_review -> pending_review
     *  - 全部维度触发 auto_pass -> auto_passed
     *  - 兜底 -> pending_review
     */
    private String decideStatus(String auditType, Map<String, BigDecimal> dimensionScores) {
        List<AuditRule> rules = auditRuleMapper.selectList(
                new LambdaQueryWrapper<AuditRule>()
                        .eq(AuditRule::getAuditType, auditType)
                        .eq(AuditRule::getEnabled, 1));

        if (rules.isEmpty()) {
            // 无规则时,基于综合分兜底
            BigDecimal max = dimensionScores.values().stream()
                    .reduce(BigDecimal.ZERO, (a, b) -> a.compareTo(b) > 0 ? a : b);
            if (max.compareTo(BigDecimal.valueOf(70)) >= 0) {
                return "auto_violation";
            }
            if (max.compareTo(BigDecimal.valueOf(40)) >= 0) {
                return "pending_review";
            }
            return "auto_passed";
        }

        // 优先级: violation > review > pass
        boolean needReview = false;
        boolean anyPassAction = false;
        for (AuditRule rule : rules) {
            BigDecimal score = dimensionScores.getOrDefault(rule.getDimension(), BigDecimal.ZERO);
            if (score == null) {
                score = BigDecimal.ZERO;
            }
            BigDecimal violationThreshold = rule.getThresholdViolation() != null
                    ? rule.getThresholdViolation() : BigDecimal.valueOf(80);
            BigDecimal suspiciousThreshold = rule.getThresholdSuspicious() != null
                    ? rule.getThresholdSuspicious() : BigDecimal.valueOf(50);
            BigDecimal passThreshold = rule.getThresholdPass() != null
                    ? rule.getThresholdPass() : BigDecimal.valueOf(20);

            String action = rule.getAction();
            if (score.compareTo(violationThreshold) >= 0) {
                if ("auto_violate".equals(action)) {
                    return "auto_violation";
                }
                needReview = true;
            } else if (score.compareTo(suspiciousThreshold) >= 0) {
                if (!"auto_pass".equals(action)) {
                    needReview = true;
                }
            } else if (score.compareTo(passThreshold) >= 0) {
                if ("manual_review".equals(action)) {
                    needReview = true;
                } else if ("auto_pass".equals(action)) {
                    anyPassAction = true;
                }
            } else {
                if ("auto_pass".equals(action)) {
                    anyPassAction = true;
                }
            }
        }
        if (needReview) {
            return "pending_review";
        }
        return anyPassAction ? "auto_passed" : "pending_review";
    }

    private String mapReviewResult(String result) {
        if (!StringUtils.hasText(result)) {
            throw new BusinessException(400, "复核结果不能为空");
        }
        switch (result) {
            case "review_passed":
            case "review_violated":
            case "false_alarm":
                return result;
            default:
                throw new BusinessException(400, "无效的复核结果: " + result
                        + ", 允许: review_passed/review_violated/false_alarm");
        }
    }

    private void applyCommonFilters(LambdaQueryWrapper<AuditRecord> wrapper, AuditRecordPageQuery query) {
        if (StringUtils.hasText(query.getAuditType())) {
            wrapper.eq(AuditRecord::getAuditType, query.getAuditType());
        }
        if (StringUtils.hasText(query.getStatus())) {
            wrapper.eq(AuditRecord::getStatus, query.getStatus());
        }
        if (StringUtils.hasText(query.getRiskLevel())) {
            wrapper.eq(AuditRecord::getRiskLevel, query.getRiskLevel());
        }
        if (StringUtils.hasText(query.getStartTime())) {
            try {
                wrapper.ge(AuditRecord::getCreateTime,
                        LocalDateTime.parse(query.getStartTime(), DATE_TIME_FORMATTER));
            } catch (Exception ignored) {
                // 忽略时间格式错误
            }
        }
        if (StringUtils.hasText(query.getEndTime())) {
            try {
                wrapper.le(AuditRecord::getCreateTime,
                        LocalDateTime.parse(query.getEndTime(), DATE_TIME_FORMATTER));
            } catch (Exception ignored) {
                // 忽略时间格式错误
            }
        }
    }
}
