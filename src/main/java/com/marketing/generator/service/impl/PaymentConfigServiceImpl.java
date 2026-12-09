package com.marketing.generator.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.marketing.generator.entity.PaymentConfig;
import com.marketing.generator.mapper.PaymentConfigMapper;
import com.marketing.generator.service.PaymentConfigService;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
public class PaymentConfigServiceImpl implements PaymentConfigService {

    private final PaymentConfigMapper paymentConfigMapper;

    public PaymentConfigServiceImpl(PaymentConfigMapper paymentConfigMapper) {
        this.paymentConfigMapper = paymentConfigMapper;
    }

    @Override
    public String get(String configKey) {
        PaymentConfig config = paymentConfigMapper.selectOne(
                new LambdaQueryWrapper<PaymentConfig>()
                        .eq(PaymentConfig::getConfigKey, configKey)
                        .eq(PaymentConfig::getEnabled, 1)
                        .last("LIMIT 1"));
        return config == null ? null : config.getConfigValue();
    }

    @Override
    public String getRaw(String configKey) {
        PaymentConfig config = paymentConfigMapper.selectOne(
                new LambdaQueryWrapper<PaymentConfig>()
                        .eq(PaymentConfig::getConfigKey, configKey)
                        .last("LIMIT 1"));
        return config == null ? null : config.getConfigValue();
    }

    @Override
    public List<PaymentConfig> listAll() {
        return paymentConfigMapper.selectList(
                new LambdaQueryWrapper<PaymentConfig>()
                        .orderByAsc(PaymentConfig::getId));
    }

    @Override
    public void saveOrUpdate(String configKey, String configValue) {
        PaymentConfig config = paymentConfigMapper.selectOne(
                new LambdaQueryWrapper<PaymentConfig>()
                        .eq(PaymentConfig::getConfigKey, configKey)
                        .last("LIMIT 1"));
        if (config == null) {
            PaymentConfig entity = new PaymentConfig();
            entity.setConfigKey(configKey);
            entity.setConfigValue(configValue);
            entity.setEnabled(1);
            paymentConfigMapper.insert(entity);
        } else {
            config.setConfigValue(configValue);
            paymentConfigMapper.updateById(config);
        }
    }

    @Override
    public Boolean isEnabled() {
        String value = get("alipay_enabled");
        return "1".equals(value);
    }
}
