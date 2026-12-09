package com.marketing.generator.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.marketing.generator.entity.SysConfig;
import com.marketing.generator.mapper.SysConfigMapper;
import com.marketing.generator.service.SysConfigService;
import org.springframework.stereotype.Service;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;

/**
 * 通用配置服务:
 *  - 配置持久化到 sys_config 表, 重启不丢失
 *  - getString 带 60 秒内存缓存(线程安全 ConcurrentHashMap)
 *  - set/setGroup 采用 upsert 逻辑并清除对应缓存
 */
@Service
public class SysConfigServiceImpl extends ServiceImpl<SysConfigMapper, SysConfig> implements SysConfigService {

    private static final long CACHE_TTL_MS = TimeUnit.SECONDS.toMillis(60);

    private final ConcurrentHashMap<String, CacheEntry> cache = new ConcurrentHashMap<>();

    @Override
    public String getString(String key) {
        if (key == null) {
            return null;
        }
        CacheEntry entry = cache.get(key);
        if (entry != null && System.currentTimeMillis() < entry.expireAt) {
            return entry.value;
        }
        if (entry != null) {
            cache.remove(key, entry);
        }
        SysConfig config = findByKey(key);
        if (config == null) {
            return null;
        }
        String value = config.getConfigValue();
        cache.put(key, new CacheEntry(value, System.currentTimeMillis() + CACHE_TTL_MS));
        return value;
    }

    @Override
    public String getString(String key, String defaultValue) {
        String value = getString(key);
        return value == null ? defaultValue : value;
    }

    @Override
    public int getInt(String key, int defaultValue) {
        String value = getString(key);
        if (value == null || value.isEmpty()) {
            return defaultValue;
        }
        try {
            return Integer.parseInt(value.trim());
        } catch (NumberFormatException e) {
            return defaultValue;
        }
    }

    @Override
    public boolean getBoolean(String key, boolean defaultValue) {
        String value = getString(key);
        if (value == null || value.isEmpty()) {
            return defaultValue;
        }
        return Boolean.parseBoolean(value.trim());
    }

    @Override
    public void set(String key, String value) {
        if (key == null) {
            return;
        }
        upsert(null, key, value);
        cache.remove(key);
    }

    @Override
    public Map<String, Object> getGroup(String group) {
        Map<String, Object> result = new LinkedHashMap<>();
        if (group == null) {
            return result;
        }
        List<SysConfig> list = this.list(new LambdaQueryWrapper<SysConfig>()
                .eq(SysConfig::getConfigGroup, group)
                .orderByAsc(SysConfig::getId));
        if (list == null) {
            return result;
        }
        for (SysConfig config : list) {
            result.put(config.getConfigKey(), convertValue(config));
        }
        return result;
    }

    @Override
    public void setGroup(String group, Map<String, Object> values) {
        if (group == null || values == null || values.isEmpty()) {
            return;
        }
        for (Map.Entry<String, Object> entry : values.entrySet()) {
            String key = entry.getKey();
            String value = entry.getValue() == null ? null : String.valueOf(entry.getValue());
            upsert(group, key, value);
            cache.remove(key);
        }
    }

    @Override
    public void clearCache() {
        cache.clear();
    }

    private SysConfig findByKey(String key) {
        return this.getOne(new LambdaQueryWrapper<SysConfig>()
                .eq(SysConfig::getConfigKey, key)
                .last("LIMIT 1"));
    }

    /**
     * upsert: 按 config_key 查询, 存在则更新 configValue(并刷新 configGroup), 不存在则插入新记录.
     * group 为 null 时, 新记录 configGroup 置 null; 已存在记录保留原 configGroup.
     */
    private void upsert(String group, String key, String value) {
        if (key == null) {
            return;
        }
        SysConfig existing = findByKey(key);
        if (existing != null) {
            existing.setConfigValue(value);
            if (group != null) {
                existing.setConfigGroup(group);
            }
            this.updateById(existing);
        } else {
            SysConfig config = new SysConfig();
            config.setConfigGroup(group);
            config.setConfigKey(key);
            config.setConfigValue(value);
            config.setValueType("string");
            config.setEnabled(1);
            this.save(config);
        }
    }

    /**
     * 按 valueType 将字符串值转换为对应的 Java 类型, 保持前端兼容:
     *  int -> Integer, boolean -> Boolean, 其它 -> String
     */
    private Object convertValue(SysConfig config) {
        String value = config.getConfigValue();
        if (value == null) {
            return null;
        }
        String type = config.getValueType();
        if ("int".equalsIgnoreCase(type)) {
            try {
                return Integer.parseInt(value.trim());
            } catch (NumberFormatException e) {
                return value;
            }
        }
        if ("boolean".equalsIgnoreCase(type)) {
            return Boolean.parseBoolean(value.trim());
        }
        return value;
    }

    private static final class CacheEntry {
        private final String value;
        private final long expireAt;

        CacheEntry(String value, long expireAt) {
            this.value = value;
            this.expireAt = expireAt;
        }
    }
}
