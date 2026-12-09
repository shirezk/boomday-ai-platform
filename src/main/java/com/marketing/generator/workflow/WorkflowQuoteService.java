package com.marketing.generator.workflow;

import com.marketing.generator.service.FeaturePointsService;
import com.marketing.generator.service.MembershipBenefitService;
import com.marketing.generator.service.PointsService;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 工作流报价：按启用的步骤与数量计算积分，不扣费。
 */
@Service
public class WorkflowQuoteService {

    private final FeaturePointsService featurePointsService;
    private final PointsService pointsService;
    private final WorkflowModelResolver modelResolver;
    private final MembershipBenefitService membershipBenefitService;

    public WorkflowQuoteService(FeaturePointsService featurePointsService,
                                PointsService pointsService,
                                WorkflowModelResolver modelResolver,
                                MembershipBenefitService membershipBenefitService) {
        this.featurePointsService = featurePointsService;
        this.pointsService = pointsService;
        this.modelResolver = modelResolver;
        this.membershipBenefitService = membershipBenefitService;
    }

    public WorkflowDtos.QuoteVO quote(Long userId, WorkflowDefinition definition,
                                      Map<String, Object> input, Map<String, Object> options) {
        if (input == null) {
            input = new LinkedHashMap<>();
        }
        if (options == null) {
            options = new LinkedHashMap<>();
        }
        String quality = quality(options);
        Map<String, Object> optionalSteps = map(options.get("optionalSteps"));
        WorkflowDtos.QuoteVO vo = new WorkflowDtos.QuoteVO();
        vo.setWorkflowCode(definition.getCode());
        vo.setEstimatedSeconds(definition.getEstimatedSeconds());
        int total = 0;
        for (WorkflowDefinition.StepDef step : definition.getSteps()) {
            boolean enabled = !step.isOptional() || optionalEnabled(step, optionalSteps);
            WorkflowDtos.StepQuote item = new WorkflowDtos.StepQuote();
            item.setStepKey(step.getKey());
            item.setName(step.getName());
            item.setFeatureCode(step.getFeatureCode());
            item.setOptional(step.isOptional());
            item.setEnabled(enabled);
            String modelType = WorkflowModelResolver.requiredModelType(step.getType());
            boolean available = modelType == null || modelResolver.available(modelType);
            item.setAvailable(available);
            boolean featureEnabled = !StringUtils.hasText(step.getFeatureCode())
                    || featurePointsService.isFeatureEnabled(step.getFeatureCode());
            boolean permitted = true;
            if (featureEnabled && StringUtils.hasText(step.getFeatureCode())
                    && userId != null && userId > 0) {
                permitted = membershipBenefitService.isFeatureAvailable(userId, step.getFeatureCode());
            }
            item.setPermitted(permitted);
            if (!enabled) {
                vo.getBreakdown().add(item);
                continue;
            }
            if (!available) {
                vo.getWarnings().add(new WorkflowDtos.Warning("MODEL_UNAVAILABLE", step.getKey(),
                        step.getName() + " 所需模型暂不可用"));
                // 可选步骤模型不可用时直接关闭，不产生费用；必选步骤保留报价，由创建接口阻断
                if (step.isOptional()) {
                    item.setEnabled(false);
                    vo.getBreakdown().add(item);
                    continue;
                }
            }
            if (!permitted) {
                vo.getWarnings().add(new WorkflowDtos.Warning("PERMISSION_DENIED", step.getKey(),
                        step.getName() + " 需要更高会员等级"));
                if (step.isOptional()) {
                    item.setEnabled(false);
                    vo.getBreakdown().add(item);
                    continue;
                }
            }
            int count = count(definition, step, input, quality);
            int cost = Math.max(0, featurePointsService.getCost(step.getFeatureCode())) * count;
            item.setPoints(cost);
            vo.getBreakdown().add(item);
            total += cost;
            if (StringUtils.hasText(step.getFeatureCode()) && !featureEnabled) {
                vo.getWarnings().add(new WorkflowDtos.Warning("FEATURE_DISABLED", step.getKey(),
                        step.getName() + " 暂未开放"));
            }
        }
        int actualTotal = 0;
        try {
            actualTotal = pointsService.previewActualAmount(userId, total);
        } catch (Exception ignored) {
            actualTotal = total;
        }
        vo.setOriginalPoints(total);
        vo.setEstimatedPoints(actualTotal);
        vo.setDiscount(total == 0 ? 1 : Math.round(actualTotal * 10000.0 / total) / 10000.0);
        vo.setExpiresAt(System.currentTimeMillis() + 10 * 60 * 1000L);
        int balance = 0;
        try {
            Integer value = pointsService.getBalance(userId);
            balance = value == null ? 0 : value;
        } catch (Exception ignored) {
            balance = 0;
        }
        vo.setBalance(balance);
        boolean sufficient = balance >= actualTotal;
        for (WorkflowDefinition.StepDef step : definition.getSteps()) {
            if (step.isOptional() && !optionalEnabled(step, optionalSteps)) {
                vo.getWarnings().add(new WorkflowDtos.Warning("OPTIONAL_STEP_OFF", step.getKey(),
                        step.getName() + " 已关闭"));
            }
        }
        if (!sufficient) {
            vo.getWarnings().add(new WorkflowDtos.Warning("POINTS_INSUFFICIENT", null,
                    "积分不足，还差 " + (actualTotal - balance) + " 积分"));
        }
        vo.setSufficient(sufficient);
        return vo;
    }

    public int estimatePoints(WorkflowDefinition definition) {
        WorkflowDtos.QuoteVO quote = quote(0L, definition, new LinkedHashMap<>(),
                Map.of("quality", "standard"));
        return quote.getEstimatedPoints();
    }

    public int count(WorkflowDefinition definition, WorkflowDefinition.StepDef step,
                     Map<String, Object> input, String quality) {
        Object billingUnits = step.getParams().get("billingUnits");
        if (billingUnits != null) {
            return Math.max(1, WorkflowTemplateRenderer.intValue(billingUnits, 1));
        }
        return switch (step.getType()) {
            case "IMAGE_GENERATE" -> imageCount(definition, step, input, quality);
            case "VIDEO_GENERATE" -> shotCount(definition, step, input, quality);
            case "PUBLISH" -> platformCount(input);
            default -> 1;
        };
    }

    private int imageCount(WorkflowDefinition definition, WorkflowDefinition.StepDef step,
                           Map<String, Object> input, String quality) {
        Map<String, Object> params = step.getParams();
        if (WorkflowTemplateRenderer.boolValue(params.get("perShot"), false)) {
            return shotCount(definition, step, input, quality);
        }
        Object count = params.get("count");
        if (count instanceof Number number) {
            return number.intValue() > 0 ? number.intValue() : 1;
        }
        if (count instanceof String text) {
            if (text.contains("imageCount") && input.get("imageCount") != null) {
                return Math.max(1, WorkflowTemplateRenderer.intValue(input.get("imageCount"), 4));
            }
            int parsed = WorkflowTemplateRenderer.intValue(text, -1);
            if (parsed > 0) {
                return parsed;
            }
        }
        Integer qualityCount = qualityValue(definition, quality, "imageCount");
        return qualityCount == null ? 1 : qualityCount;
    }

    public int shotCount(WorkflowDefinition definition, WorkflowDefinition.StepDef step,
                         Map<String, Object> input, String quality) {
        int duration = WorkflowTemplateRenderer.intValue(input.get("duration"), 30);
        if (duration <= 15) {
            return 2;
        }
        if (duration <= 30) {
            return 3;
        }
        Integer qualityShots = qualityValue(definition, quality, "videoShots");
        return qualityShots == null ? 5 : qualityShots;
    }

    private int platformCount(Map<String, Object> input) {
        Object platforms = input.get("platforms");
        if (platforms instanceof List<?> list && !list.isEmpty()) {
            return list.size();
        }
        return 1;
    }

    private Integer qualityValue(WorkflowDefinition definition, String quality, String key) {
        Map<String, Object> profile = definition.getQualityProfiles().get(quality);
        if (profile == null) {
            profile = definition.getQualityProfiles().get("standard");
        }
        if (profile == null || profile.get(key) == null) {
            return null;
        }
        return WorkflowTemplateRenderer.intValue(profile.get(key), 1);
    }

    private boolean optionalEnabled(WorkflowDefinition.StepDef step, Map<String, Object> optionalSteps) {
        if (optionalSteps.containsKey(step.getKey())) {
            return WorkflowTemplateRenderer.boolValue(optionalSteps.get(step.getKey()), step.isDefaultEnabled());
        }
        return step.isDefaultEnabled();
    }

    private String quality(Map<String, Object> options) {
        Object value = options.get("quality");
        String quality = value == null ? "standard" : String.valueOf(value);
        return List.of("fast", "standard", "fine").contains(quality) ? quality : "standard";
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> map(Object value) {
        if (value instanceof Map<?, ?> source) {
            Map<String, Object> result = new LinkedHashMap<>();
            for (Map.Entry<?, ?> entry : source.entrySet()) {
                result.put(String.valueOf(entry.getKey()), entry.getValue());
            }
            return result;
        }
        return new LinkedHashMap<>();
    }

    public List<WorkflowDtos.StepQuote> enabledBreakdown(WorkflowDtos.QuoteVO quote) {
        List<WorkflowDtos.StepQuote> result = new ArrayList<>();
        for (WorkflowDtos.StepQuote item : quote.getBreakdown()) {
            if (item.isEnabled()) {
                result.add(item);
            }
        }
        return result;
    }
}
