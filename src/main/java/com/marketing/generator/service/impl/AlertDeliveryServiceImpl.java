package com.marketing.generator.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.marketing.generator.entity.SystemAlert;
import com.marketing.generator.mapper.SystemAlertMapper;
import com.marketing.generator.service.AlertDeliveryService;
import com.marketing.generator.service.MailService;
import com.marketing.generator.service.SysConfigService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import org.springframework.web.client.RestTemplate;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * B11 实现：告警先落库，再按配置投递邮件与 Webhook；所有外部投递失败均被吞掉，避免影响业务线程。
 */
@Service
public class AlertDeliveryServiceImpl implements AlertDeliveryService {

    private static final Logger log = LoggerFactory.getLogger(AlertDeliveryServiceImpl.class);

    public static final String CONFIG_EMAIL_RECIPIENTS = "alert.email.recipients";
    public static final String CONFIG_WEBHOOK_URL = "alert.webhook.url";
    public static final String CONFIG_SILENCE_MINUTES = "alert.silence.minutes";

    private final SystemAlertMapper systemAlertMapper;
    private final SysConfigService sysConfigService;
    private final MailService mailService;
    private RestTemplate restTemplate = createRestTemplate();

    public AlertDeliveryServiceImpl(SystemAlertMapper systemAlertMapper,
                                    SysConfigService sysConfigService,
                                    MailService mailService) {
        this.systemAlertMapper = systemAlertMapper;
        this.sysConfigService = sysConfigService;
        this.mailService = mailService;
    }

    private static RestTemplate createRestTemplate() {
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(3000);
        factory.setReadTimeout(3000);
        return new RestTemplate(factory);
    }

    @Override
    public SystemAlert deliver(String type, String level, String title, String content) {
        int silenceMinutes = sysConfigService.getInt(CONFIG_SILENCE_MINUTES, 0);
        if (silenceMinutes > 0 && inSilenceWindow(type, title, silenceMinutes)) {
            log.info("[告警投递] 命中静默窗口, type={}, title={}, window={}min", type, title, silenceMinutes);
            return null;
        }
        SystemAlert alert = persist(type, level, title, content);
        sendEmail(title, content);
        postWebhook(alert);
        return alert;
    }

    /** 静默窗口：同类型 + 同标题在窗口内已投递过则跳过 */
    private boolean inSilenceWindow(String type, String title, int minutes) {
        try {
            Long count = systemAlertMapper.selectCount(new LambdaQueryWrapper<SystemAlert>()
                    .eq(SystemAlert::getType, type)
                    .eq(SystemAlert::getTitle, title)
                    .ge(SystemAlert::getCreateTime, LocalDateTime.now().minusMinutes(minutes)));
            return count != null && count > 0;
        } catch (Exception e) {
            log.warn("[告警投递] 静默检查失败, 按未命中处理", e);
            return false;
        }
    }

    @Override
    public Map<String, Object> sendTestNotification() {
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("email", testEmail());
        result.put("webhook", testWebhook());
        return result;
    }

    private Map<String, Object> testEmail() {
        Map<String, Object> email = new LinkedHashMap<>();
        String recipients = sysConfigService.getString(CONFIG_EMAIL_RECIPIENTS);
        if (!StringUtils.hasText(recipients)) {
            email.put("configured", false);
            email.put("success", false);
            email.put("message", "未配置邮件收件人");
            return email;
        }
        List<String> targets = new ArrayList<>();
        for (String raw : recipients.split(",")) {
            if (StringUtils.hasText(raw)) {
                targets.add(raw.trim());
            }
        }
        List<String> errors = new ArrayList<>();
        int submitted = 0;
        for (String email1 : targets) {
            try {
                mailService.sendNotificationEmail(email1, "[MarketGen 告警] 通知渠道测试",
                        "这是一条告警通知测试消息。收到此邮件说明邮件通道配置可用。");
                submitted++;
            } catch (Exception e) {
                errors.add(email1 + ": " + e.getMessage());
            }
        }
        email.put("configured", true);
        email.put("success", submitted > 0);
        email.put("submitted", submitted);
        email.put("message", submitted > 0
                ? "测试邮件已提交发送，请检查收件箱（若未收到请核对邮件配置）"
                : "邮件发送失败：" + String.join("; ", errors));
        return email;
    }

    private Map<String, Object> testWebhook() {
        Map<String, Object> webhook = new LinkedHashMap<>();
        String url = sysConfigService.getString(CONFIG_WEBHOOK_URL);
        if (!StringUtils.hasText(url)) {
            webhook.put("configured", false);
            webhook.put("success", false);
            webhook.put("message", "未配置 Webhook 地址");
            return webhook;
        }
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("type", "test");
        payload.put("level", "info");
        payload.put("title", "告警通知渠道测试");
        payload.put("content", "这是一条告警通知测试消息。收到此请求说明 Webhook 配置可用。");
        payload.put("source", "marketgen-backend");
        try {
            HttpHeaders headers = new HttpHeaders();
            headers.setContentType(MediaType.APPLICATION_JSON);
            restTemplate.postForEntity(url.trim(), new HttpEntity<>(payload, headers), String.class);
            webhook.put("configured", true);
            webhook.put("success", true);
            webhook.put("message", "Webhook 测试请求已成功送达");
        } catch (Exception e) {
            webhook.put("configured", true);
            webhook.put("success", false);
            webhook.put("message", "Webhook 投递失败：" + e.getMessage());
        }
        return webhook;
    }

    private SystemAlert persist(String type, String level, String title, String content) {
        SystemAlert alert = new SystemAlert();
        alert.setType(type);
        alert.setLevel(level);
        alert.setTitle(title);
        alert.setContent(content);
        alert.setSource("marketgen-backend");
        alert.setStatus("active");
        LocalDateTime now = LocalDateTime.now();
        alert.setCreateTime(now);
        alert.setUpdateTime(now);
        try {
            systemAlertMapper.insert(alert);
            return alert;
        } catch (Exception e) {
            log.error("[告警投递] 落库失败, type={}, title={}", type, title, e);
            return null;
        }
    }

    private void sendEmail(String title, String content) {
        try {
            String recipients = sysConfigService.getString(CONFIG_EMAIL_RECIPIENTS);
            if (!StringUtils.hasText(recipients)) {
                return;
            }
            for (String raw : recipients.split(",")) {
                String email = raw.trim();
                if (StringUtils.hasText(email)) {
                    mailService.sendNotificationEmail(email, "[MarketGen 告警] " + title, content);
                }
            }
        } catch (Exception e) {
            log.error("[告警投递] 邮件投递失败, title={}", title, e);
        }
    }

    private void postWebhook(SystemAlert alert) {
        try {
            String url = sysConfigService.getString(CONFIG_WEBHOOK_URL);
            if (!StringUtils.hasText(url)) {
                return;
            }
            Map<String, Object> payload = new LinkedHashMap<>();
            payload.put("type", alert == null ? null : alert.getType());
            payload.put("level", alert == null ? null : alert.getLevel());
            payload.put("title", alert == null ? null : alert.getTitle());
            payload.put("content", alert == null ? null : alert.getContent());
            payload.put("source", "marketgen-backend");
            HttpHeaders headers = new HttpHeaders();
            headers.setContentType(MediaType.APPLICATION_JSON);
            restTemplate.postForEntity(url.trim(), new HttpEntity<>(payload, headers), String.class);
        } catch (Exception e) {
            log.error("[告警投递] Webhook 投递失败, title={}", alert == null ? null : alert.getTitle(), e);
        }
    }
}
