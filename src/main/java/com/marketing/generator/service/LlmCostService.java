package com.marketing.generator.service;

import cn.hutool.json.JSONObject;
import cn.hutool.json.JSONUtil;
import com.marketing.generator.config.LlmRateCardProperties;
import com.marketing.generator.entity.SysLlmModel;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.math.RoundingMode;

/**
 * LLM 成本计量：按 token 用量 × 费率卡计算单次调用成本。
 * 费率优先级：sys_llm_model.price_config（按模型覆盖）> app.llm.rate-cards（按 provider）。
 */
@Service
public class LlmCostService {

    private static final BigDecimal MILLION = BigDecimal.valueOf(1_000_000L);
    private static final int SCALE = 6;

    private final LlmRateCardProperties properties;

    public LlmCostService(LlmRateCardProperties properties) {
        this.properties = properties;
    }

    /**
     * 计算一次调用的成本；无可用费率时返回 null（不计量）。
     */
    public LlmCost compute(SysLlmModel model, int promptTokens, int completionTokens) {
        if (model == null || (promptTokens <= 0 && completionTokens <= 0)) {
            return null;
        }
        BigDecimal inPrice = null;
        BigDecimal outPrice = null;
        String currency = "CNY";
        boolean currencyFromModel = false;

        // 1) 按模型覆盖：sys_llm_model.price_config
        if (StringUtils.hasText(model.getPriceConfig())) {
            try {
                JSONObject cfg = JSONUtil.parseObj(model.getPriceConfig());
                inPrice = decimal(cfg.get("inputPerMillion"));
                outPrice = decimal(cfg.get("outputPerMillion"));
                String c = cfg.getStr("currency");
                if (StringUtils.hasText(c)) {
                    currency = c;
                    currencyFromModel = true;
                }
            } catch (Exception ignore) {
                // price_config 非法时回退到 provider 默认费率
            }
        }

        // 2) 回退到 provider 费率卡（仅补充模型未指定的单价/币种）
        if (model.getProvider() != null) {
            LlmRateCardProperties.RateCard rc = properties.getRateCards().get(model.getProvider());
            if (rc != null) {
                if (inPrice == null) {
                    inPrice = rc.getInputPerMillion();
                }
                if (outPrice == null) {
                    outPrice = rc.getOutputPerMillion();
                }
                if (!currencyFromModel && StringUtils.hasText(rc.getCurrency())) {
                    currency = rc.getCurrency();
                }
            }
        }

        if (inPrice == null && outPrice == null) {
            return null;
        }

        BigDecimal amount = BigDecimal.ZERO;
        if (inPrice != null && promptTokens > 0) {
            amount = amount.add(inPrice.multiply(BigDecimal.valueOf(promptTokens))
                    .divide(MILLION, SCALE, RoundingMode.HALF_UP));
        }
        if (outPrice != null && completionTokens > 0) {
            amount = amount.add(outPrice.multiply(BigDecimal.valueOf(completionTokens))
                    .divide(MILLION, SCALE, RoundingMode.HALF_UP));
        }
        return new LlmCost(amount, currency);
    }

    private BigDecimal decimal(Object value) {
        if (value == null) {
            return null;
        }
        try {
            return new BigDecimal(value.toString());
        } catch (Exception e) {
            return null;
        }
    }
}
