package com.marketing.generator.service.impl;

import java.time.LocalDateTime;

/**
 * 发布状态机纯函数集合，便于单测覆盖。
 */
public final class PublishStatusResolver {

    public static final String PENDING = "pending";
    public static final String PUBLISHING = "publishing";
    public static final String COMPLETED = "completed";
    public static final String PARTIAL_SUCCESS = "partial_success";
    public static final String FAILED = "failed";
    public static final String CANCELLED = "cancelled";
    public static final String PAUSED = "paused";

    private PublishStatusResolver() {
    }

    /**
     * 是否处于可取消状态：仅尚未开始执行的发布流允许取消（publishing 及终态不可取消）。
     */
    public static boolean canCancel(String status) {
        return PENDING.equalsIgnoreCase(status) || PAUSED.equalsIgnoreCase(status);
    }

    /**
     * 是否处于终态（不可再被调度器领取或手动执行）。
     */
    public static boolean isTerminal(String status) {
        return COMPLETED.equalsIgnoreCase(status)
                || PARTIAL_SUCCESS.equalsIgnoreCase(status)
                || CANCELLED.equalsIgnoreCase(status);
    }

    /**
     * 将 AiToEarn 返回的状态映射到本地 publish_record 状态。
     */
    public static String mapAitoEarnStatus(String status) {
        if (status == null) {
            return PENDING;
        }
        String s = status.toLowerCase();
        if (s.contains("success") || s.contains("done") || s.contains("complete")) {
            return "success";
        }
        if (s.contains("fail") || s.contains("error")) {
            return "failed";
        }
        if (s.contains("running") || s.contains("pending") || s.contains("processing")) {
            return PENDING;
        }
        return s;
    }

    /**
     * 根据各平台结果推导发布流状态。
     * <ul>
     *   <li>仍有平台处理中且未失败：publishing（继续轮询）</li>
     *   <li>全部成功：completed</li>
     *   <li>部分成功：partial_success</li>
     *   <li>全部失败：failed</li>
     * </ul>
     */
    public static String resolveFinalStatus(int total, int success, int failed, int pending) {
        if (total <= 0) {
            return FAILED;
        }
        if (pending > 0) {
            return PUBLISHING;
        }
        if (success >= total) {
            return COMPLETED;
        }
        if (success > 0) {
            return PARTIAL_SUCCESS;
        }
        return failed > 0 ? FAILED : PUBLISHING;
    }

    /**
     * 指数退避：第 n 次失败后 2^n 分钟，最多 30 分钟。
     */
    public static LocalDateTime nextRetryAt(int attemptCount) {
        int minutes = (int) Math.min(30, Math.pow(2, Math.max(1, attemptCount)));
        return LocalDateTime.now().plusMinutes(minutes);
    }
}
