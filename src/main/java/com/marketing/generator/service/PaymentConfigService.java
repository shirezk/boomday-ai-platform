package com.marketing.generator.service;

import com.marketing.generator.entity.PaymentConfig;

import java.util.List;

public interface PaymentConfigService {

    String get(String configKey);

    String getRaw(String configKey);

    List<PaymentConfig> listAll();

    void saveOrUpdate(String configKey, String configValue);

    Boolean isEnabled();
}
