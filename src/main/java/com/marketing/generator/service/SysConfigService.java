package com.marketing.generator.service;

import java.util.Map;

public interface SysConfigService {

    /**
     * 获取字符串配置值(带 60 秒内存缓存)
     *
     * @param key 配置键
     * @return 配置值, 不存在返回 null
     */
    String getString(String key);

    /**
     * 获取字符串配置值(带默认值)
     *
     * @param key          配置键
     * @param defaultValue 默认值
     * @return 配置值, 不存在返回 defaultValue
     */
    String getString(String key, String defaultValue);

    /**
     * 获取整数配置值
     *
     * @param key          配置键
     * @param defaultValue 默认值
     * @return 配置值, 不存在或解析失败返回 defaultValue
     */
    int getInt(String key, int defaultValue);

    /**
     * 获取布尔配置值
     *
     * @param key          配置键
     * @param defaultValue 默认值
     * @return 配置值, 不存在或解析失败返回 defaultValue
     */
    boolean getBoolean(String key, boolean defaultValue);

    /**
     * 设置配置值(upsert), 并清除该 key 的缓存
     *
     * @param key   配置键
     * @param value 配置值
     */
    void set(String key, String value);

    /**
     * 获取整个分组的配置
     *
     * @param group 配置分组
     * @return Map<configKey, configValue>, 保留插入顺序
     */
    Map<String, Object> getGroup(String group);

    /**
     * 批量设置分组配置
     *
     * @param group  配置分组
     * @param values 配置项
     */
    void setGroup(String group, Map<String, Object> values);

    /**
     * 清除所有缓存
     */
    void clearCache();
}
