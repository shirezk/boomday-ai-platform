package com.marketing.generator.service;

import java.time.Duration;

/**
 * Agent SSE 会话持久化服务（B2）。
 * 所有方法对 DB 异常做兜底，绝不影响 SSE 主流程。
 */
public interface AgentSessionService {

    /** 打开/重开会话（幂等）：状态置为 active。 */
    void openSession(Long userId, Long taskId);

    /** 心跳：刷新 last_active_at。 */
    void touch(Long taskId);

    /** 正常关闭：状态置为 closed。 */
    void close(Long taskId);

    /** 超时关闭：状态置为 expired。 */
    void expire(Long taskId);

    /** 批量过期：把 last_active_at 早于 idleTimeout 的 active 会话标为 expired，返回数量。 */
    int expireStale(Duration idleTimeout);
}
