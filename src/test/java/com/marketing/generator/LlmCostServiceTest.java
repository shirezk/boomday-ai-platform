package com.marketing.generator;

import com.marketing.generator.config.LlmRateCardProperties;
import com.marketing.generator.entity.SysLlmModel;
import com.marketing.generator.service.LlmCost;
import com.marketing.generator.service.LlmCostService;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

class LlmCostServiceTest {

    private LlmCostService serviceWith(LlmRateCardProperties props) {
        return new LlmCostService(props);
    }

    @Test
    void nullWhenNoPricing() {
        LlmCostService svc = serviceWith(new LlmRateCardProperties());
        SysLlmModel m = new SysLlmModel();
        m.setProvider("deepseek");
        assertNull(svc.compute(m, 100, 100));
    }

    @Test
    void nullWhenZeroTokens() {
        LlmCostService svc = serviceWith(new LlmRateCardProperties());
        SysLlmModel m = new SysLlmModel();
        m.setProvider("deepseek");
        m.setPriceConfig("{\"inputPerMillion\":1.0}");
        assertNull(svc.compute(m, 0, 0));
    }

    @Test
    void modelPriceConfigOverrideComputesCost() {
        LlmCostService svc = serviceWith(new LlmRateCardProperties());
        SysLlmModel m = new SysLlmModel();
        m.setProvider("deepseek");
        m.setPriceConfig("{\"inputPerMillion\":1.0,\"outputPerMillion\":2.0,\"currency\":\"USD\"}");
        LlmCost c = svc.compute(m, 1_000_000, 500_000);
        assertNotNull(c);
        assertEquals(0, c.amount().compareTo(new BigDecimal("2.000000")));
        assertEquals("USD", c.currency());
    }

    @Test
    void providerRateCardFallbackComputesCost() {
        LlmRateCardProperties props = new LlmRateCardProperties();
        LlmRateCardProperties.RateCard rc = new LlmRateCardProperties.RateCard();
        rc.setInputPerMillion(new BigDecimal("3.0"));
        rc.setOutputPerMillion(new BigDecimal("6.0"));
        rc.setCurrency("CNY");
        props.getRateCards().put("minimax_llm", rc);
        LlmCostService svc = serviceWith(props);
        SysLlmModel m = new SysLlmModel();
        m.setProvider("minimax_llm");
        LlmCost c = svc.compute(m, 100, 100);
        assertNotNull(c);
        assertEquals(0, c.amount().compareTo(new BigDecimal("0.000900")));
        assertEquals("CNY", c.currency());
    }

    @Test
    void modelPriceTakesPrecedenceAndProviderFillsMissing() {
        LlmRateCardProperties props = new LlmRateCardProperties();
        LlmRateCardProperties.RateCard rc = new LlmRateCardProperties.RateCard();
        rc.setOutputPerMillion(new BigDecimal("4.0"));
        props.getRateCards().put("deepseek", rc);
        LlmCostService svc = serviceWith(props);
        SysLlmModel m = new SysLlmModel();
        m.setProvider("deepseek");
        m.setPriceConfig("{\"inputPerMillion\":1.0}");
        LlmCost c = svc.compute(m, 100, 100);
        assertNotNull(c);
        // input 来自模型(1.0)，output 回退到 provider(4.0)
        assertEquals(0, c.amount().compareTo(new BigDecimal("0.000500")));
    }

    @Test
    void invalidPriceConfigFallsBackToProviderCard() {
        LlmRateCardProperties props = new LlmRateCardProperties();
        LlmRateCardProperties.RateCard rc = new LlmRateCardProperties.RateCard();
        rc.setInputPerMillion(new BigDecimal("2.0"));
        rc.setOutputPerMillion(new BigDecimal("2.0"));
        props.getRateCards().put("deepseek", rc);
        LlmCostService svc = serviceWith(props);
        SysLlmModel m = new SysLlmModel();
        m.setProvider("deepseek");
        m.setPriceConfig("not-json");
        LlmCost c = svc.compute(m, 100, 0);
        assertNotNull(c);
        assertEquals(0, c.amount().compareTo(new BigDecimal("0.000200")));
    }
}
