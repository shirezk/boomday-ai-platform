package com.marketing.generator.engine;

import com.marketing.generator.entity.GenTask;

/**
 * 模块处理器接口，各 AI 模块实现此接口
 */
public interface ModuleProcessor {

    /**
     * 支持的模块标识
     */
    String supportedModule();

    /**
     * 处理任务
     */
    void process(GenTask task);

    /**
     * 是否支持该任务类型
     */
    default boolean supportsTaskType(String taskType) {
        return true;
    }
}
