package com.marketing.generator.common;

/**
 * B3 任务取消：执行检查点检测到取消信号时抛出，由任务队列捕获并将任务置为 CANCELLED（不计为失败、不重试）。
 */
public class TaskCancelledException extends RuntimeException {

    public TaskCancelledException(String message) {
        super(message);
    }
}
