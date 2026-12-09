package com.marketing.generator.service;

import java.math.BigDecimal;

/**
 * 一次 LLM 调用的成本计量结果。
 */
public record LlmCost(BigDecimal amount, String currency) {
}
