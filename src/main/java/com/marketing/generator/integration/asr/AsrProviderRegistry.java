package com.marketing.generator.integration.asr;

import com.marketing.generator.common.BusinessException;
import com.marketing.generator.config.AsrProperties;
import jakarta.annotation.PostConstruct;
import org.springframework.stereotype.Component;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * ASR 供应商注册表。Spring 自动收集所有 AsrProvider 实现，
 * 按配置解析当前供应商；配置错误时启动失败，避免运行时才发现。
 */
@Component
public class AsrProviderRegistry {

    private final Map<String, AsrProvider> providers;
    private final AsrProperties properties;

    public AsrProviderRegistry(List<AsrProvider> providerList, AsrProperties properties) {
        Map<String, AsrProvider> map = new LinkedHashMap<>();
        if (providerList != null) {
            for (AsrProvider provider : providerList) {
                AsrProvider previous = map.put(provider.provider(), provider);
                if (previous != null) {
                    throw new IllegalStateException("重复的 ASR provider: " + provider.provider());
                }
            }
        }
        this.providers = Collections.unmodifiableMap(map);
        this.properties = properties;
    }

    @PostConstruct
    public void validateConfiguredProvider() {
        String configured = properties.getProvider();
        if (configured == null || configured.isBlank() || !providers.containsKey(configured)) {
            throw new IllegalStateException("ASR provider 配置无效: " + configured
                    + "，可用: " + providers.keySet());
        }
    }

    public AsrProvider get(String providerCode) {
        String code = providerCode == null || providerCode.isBlank()
                ? properties.getProvider() : providerCode;
        AsrProvider provider = providers.get(code);
        if (provider == null) {
            throw new BusinessException(500, "不支持的 ASR provider: " + code
                    + "，可用: " + providers.keySet());
        }
        return provider;
    }

    public AsrProvider current() {
        return get(properties.getProvider());
    }

    public Set<String> availableProviders() {
        return providers.keySet();
    }
}
