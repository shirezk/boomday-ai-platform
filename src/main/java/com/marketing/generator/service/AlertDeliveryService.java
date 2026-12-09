package com.marketing.generator.service;

import com.marketing.generator.entity.SystemAlert;

import java.util.Map;

/**
 * B11 告警投递：把告警落库到 system_alerts（管理端告警中心），并 best-effort 投递邮件与 Webhook。
 */
public interface AlertDeliveryService {

    /**
     * 投递一条告警。邮件与 Webhook 失败只记日志，不影响调用方主流程。
     * 静默窗口内的相同类型+标题告警会被跳过。
     *
     * @return 落库后的告警实体；落库失败或命中静默窗口时返回 null
     */
    SystemAlert deliver(String type, String level, String title, String content);

    /**
     * 发送测试通知，返回邮件与 Webhook 各自的配置与投递结果，用于管理端“测试发送”。
     */
    Map<String, Object> sendTestNotification();
}
