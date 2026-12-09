package com.marketing.generator.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * LLM 厂商费率卡配置（按 provider 配置每百万 token 的输入/输出单价）。
 * 可被 sys_llm_model.price_config 的同名字段按模型覆盖。
 * 示例：
 * <pre>
 * app:
 *   llm:
 *     rate-cards:
 *       deepseek:
 *         input-per-million: 1.0
 *         output-per-million: 2.0
 *         currency: CNY
 * </pre>
 */
@Component
@ConfigurationProperties(prefix = "app.llm")
public class LlmRateCardProperties {

    private Map<String, RateCard> rateCards = new LinkedHashMap<>();

    public Map<String, RateCard> getRateCards() {
        return rateCards;
    }

    public void setRateCards(Map<String, RateCard> rateCards) {
        this.rateCards = rateCards;
    }

    public static class RateCard {
        private BigDecimal inputPerMillion;
        private BigDecimal outputPerMillion;
        private String currency = "CNY";

        public BigDecimal getInputPerMillion() {
            return inputPerMillion;
        }

        public void setInputPerMillion(BigDecimal inputPerMillion) {
            this.inputPerMillion = inputPerMillion;
        }

        public BigDecimal getOutputPerMillion() {
            return outputPerMillion;
        }

        public void setOutputPerMillion(BigDecimal outputPerMillion) {
            this.outputPerMillion = outputPerMillion;
        }

        public String getCurrency() {
            return currency;
        }

        public void setCurrency(String currency) {
            this.currency = currency;
        }
    }
}
