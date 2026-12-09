package com.marketing.generator.service;

import com.marketing.generator.common.BusinessException;
import com.marketing.generator.dto.FieldAssistRequest;
import com.marketing.generator.dto.GenerateRequest;
import com.marketing.generator.dto.LlmModelOptionVO;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 工作流表单字段 AI 帮写：只生成单个字段内容，不走完整营销报告生成管线。
 * <p>
 * 生成前按品牌或品类做联网检索，检索结果仅作为字段创作的参考事实。
 */
@Slf4j
@Service
public class FieldAssistService {

    private static final String FEATURE_CODE = "marketing:generate";
    private static final String MODULE = "marketing";
    private static final String SCENE = "field_assist";
    private static final int TEXT_MAX_CHARS = 60;
    private static final int TEXTAREA_MAX_CHARS = 300;
    private static final int ABSOLUTE_MAX_CHARS = 600;

    private static final String SYSTEM_PROMPT =
            "你是资深中文内容策划，负责为创作工作流的单个表单字段生成可直接使用的内容。\n"
            + "必须遵守：\n"
            + "1. 只输出该字段的最终内容，不要输出标题、报告、前言、解释、来源说明或 Markdown 标题。\n"
            + "2. 单行文本只写一行；多行文本按需要分条，用换行分隔。\n"
            + "3. 不得编造未提供的产品参数、价格、销量、认证或用户评价。\n"
            + "4. 不使用极限词：最好、第一、绝对、100%、国家级、顶级、万能、永久、零风险、史无前例。\n"
            + "5. 若提供了联网检索资料，只提炼与字段相关的事实，不要提及联网、搜索或资料。";

    @Value("${app.llm.default-model:deepseek-v4-flash}")
    private String defaultLlmModel;

    private final LlmDispatchService llmDispatchService;
    private final UserLlmService userLlmService;
    private final BrandResearchService brandResearchService;
    private final FeaturePointsService featurePointsService;
    private final PointsService pointsService;

    public FieldAssistService(LlmDispatchService llmDispatchService,
                              UserLlmService userLlmService,
                              BrandResearchService brandResearchService,
                              FeaturePointsService featurePointsService,
                              PointsService pointsService) {
        this.llmDispatchService = llmDispatchService;
        this.userLlmService = userLlmService;
        this.brandResearchService = brandResearchService;
        this.featurePointsService = featurePointsService;
        this.pointsService = pointsService;
    }

    public Map<String, Object> assist(FieldAssistRequest req, Long userId) {
        if (userId == null) {
            throw new BusinessException(401, "未登录");
        }
        String label = req == null || !StringUtils.hasText(req.getFieldLabel())
                ? "" : req.getFieldLabel().trim();
        if (label.isEmpty()) {
            throw new BusinessException(400, "字段名称不能为空");
        }
        if (!featurePointsService.isFeatureEnabled(FEATURE_CODE)) {
            throw new BusinessException(403, "该功能暂未开放");
        }
        String modelCode = resolveModel(userId, req.getLlmModel());
        int cost = featurePointsService.getCost(FEATURE_CODE);
        if (cost > 0) {
            pointsService.deduct(userId, cost, null, FEATURE_CODE, "AI帮写: " + label, MODULE);
        }

        String brand = StringUtils.hasText(req.getBrand()) ? req.getBrand().trim() : "";
        BrandResearchService.Research research = research(req, brand, userId);
        int limit = resolveLimit(req);
        String userPrompt = buildUserPrompt(req, label, brand, research, limit);
        String raw;
        try {
            raw = llmDispatchService.chat(modelCode, SYSTEM_PROMPT, userPrompt, SCENE);
        } catch (BusinessException e) {
            throw e;
        } catch (Exception e) {
            log.error("AI 帮写失败 field={}: {}", label, e.getMessage(), e);
            throw new BusinessException(500, "AI 帮写失败: " + e.getMessage());
        }
        String content = clean(raw, label);
        if (!StringUtils.hasText(content)) {
            throw new BusinessException(500, "AI 未返回内容，请稍后重试");
        }
        if (content.length() > limit) {
            content = content.substring(0, limit).trim();
        }

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("content", content);
        result.put("brandSearchUsed", research.used());
        result.put("brandSearchSources", research.sources());
        return result;
    }

    private BrandResearchService.Research research(FieldAssistRequest req, String brand, Long userId) {
        if (Boolean.FALSE.equals(req.getEnableBrandSearch())) {
            return BrandResearchService.Research.EMPTY;
        }
        GenerateRequest searchReq = new GenerateRequest();
        searchReq.setBrand(brand);
        searchReq.setBrandId(req.getBrandId());
        searchReq.setPlatform(req.getPlatform());
        searchReq.setSearchQuery(req.getSearchQuery());
        searchReq.setEnableBrandSearch(true);
        return brandResearchService.enrich(searchReq, userId);
    }

    private String buildUserPrompt(FieldAssistRequest req, String label, String brand,
                                   BrandResearchService.Research research, int limit) {
        StringBuilder sb = new StringBuilder();
        if (StringUtils.hasText(req.getWorkflowName())) {
            sb.append("创作工作流：").append(req.getWorkflowName().trim()).append('\n');
        }
        sb.append("目标字段：").append(label);
        String typeLabel = typeLabel(req.getFieldType());
        if (typeLabel != null) {
            sb.append("（").append(typeLabel).append("）");
        }
        sb.append('\n');
        List<String> options = req.getOptions();
        if (options != null && !options.isEmpty()) {
            sb.append("可选值：").append(String.join("、", options))
                    .append("。只能选择一个，直接输出选项值。\n");
        } else {
            sb.append("字数要求：不超过 ").append(limit).append(" 字。\n");
        }
        sb.append("品牌：").append(brand.isEmpty() ? "通用（未指定品牌）" : brand).append('\n');
        if (StringUtils.hasText(req.getPlatform())) {
            sb.append("目标平台：").append(req.getPlatform().trim()).append('\n');
        }
        if (StringUtils.hasText(req.getContext())) {
            sb.append("其他已填写信息：\n").append(req.getContext().trim()).append('\n');
        }
        if (research.used()) {
            sb.append("联网检索资料：\n").append(research.contextText()).append('\n');
        }
        sb.append("请直接输出该字段内容，不要输出字段名或其他说明。");
        return sb.toString();
    }

    private int resolveLimit(FieldAssistRequest req) {
        Integer configured = req.getMaxLength();
        if (configured != null && configured > 0) {
            return Math.min(configured, ABSOLUTE_MAX_CHARS);
        }
        return "textarea".equals(req.getFieldType()) ? TEXTAREA_MAX_CHARS : TEXT_MAX_CHARS;
    }

    private String typeLabel(String fieldType) {
        if (fieldType == null) {
            return null;
        }
        return switch (fieldType) {
            case "text" -> "单行短文本";
            case "textarea" -> "多行文本";
            case "select", "radio" -> "单选";
            default -> null;
        };
    }

    private String resolveModel(Long userId, String requested) {
        if (StringUtils.hasText(requested)) {
            userLlmService.checkModelAccess(userId, requested);
            return requested;
        }
        if (StringUtils.hasText(defaultLlmModel) && userLlmService.hasModelAccess(userId, defaultLlmModel)) {
            return defaultLlmModel;
        }
        List<LlmModelOptionVO> available = userLlmService.getAvailableModels(userId);
        if (available != null && !available.isEmpty()) {
            return available.get(0).getCode();
        }
        throw new BusinessException(403, "当前账号未分配可用的大模型，请联系管理员");
    }

    /**
     * 清理模型输出：去掉代码块、Markdown 标题、字段名前缀与包裹引号，保证可直接回填表单。
     */
    private String clean(String raw, String label) {
        String text = raw == null ? "" : raw.trim();
        if (text.startsWith("```")) {
            int firstBreak = text.indexOf('\n');
            text = firstBreak > 0 ? text.substring(firstBreak + 1) : "";
            int fenceEnd = text.lastIndexOf("```");
            if (fenceEnd >= 0) {
                text = text.substring(0, fenceEnd);
            }
            text = text.trim();
        }
        text = text.replaceFirst("^#{1,6}\\s*", "").trim();
        for (String sep : List.of("：", ":")) {
            String prefix = label + sep;
            if (text.startsWith(prefix)) {
                text = text.substring(prefix.length()).trim();
                break;
            }
        }
        if (text.length() > 1 && text.startsWith("\"") && text.endsWith("\"")) {
            text = text.substring(1, text.length() - 1).trim();
        }
        return text;
    }
}
