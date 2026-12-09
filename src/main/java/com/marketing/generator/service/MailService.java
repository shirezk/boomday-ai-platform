package com.marketing.generator.service;

import com.marketing.generator.common.AesUtil;
import com.marketing.generator.common.BusinessException;
import com.marketing.generator.entity.SysMailConfig;
import jakarta.mail.internet.AddressException;
import jakarta.mail.internet.InternetAddress;
import jakarta.mail.internet.MimeMessage;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.JavaMailSenderImpl;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import java.util.Properties;

@Component
public class MailService {

    private static final Logger log = LoggerFactory.getLogger(MailService.class);

    private final MailConfigService mailConfigService;
    private final AesUtil aesUtil;

    public MailService(MailConfigService mailConfigService, AesUtil aesUtil) {
        this.mailConfigService = mailConfigService;
        this.aesUtil = aesUtil;
    }

    public void sendVideoSuccessNotification(String email, String brand, String platform, String videoUrl) {
        if (!StringUtils.hasText(email)) {
            log.warn("用户邮箱为空，跳过视频生成成功邮件通知, brand={}, platform={}", brand, platform);
            return;
        }
        try {
            SysMailConfig config = mailConfigService.getEnabledConfig();
            JavaMailSender sender = buildSender(config);
            String from = resolveFromAddress(config);
            String text = String.format(
                    "您好，\n\n您的营销视频已生成成功！\n\n品牌：%s\n平台：%s\n视频链接：%s\n\n请在「任务历史」中查看完整结果。\n\n—— MarketGen AI 综合平台",
                    brand, platform, videoUrl);
            doSend(sender, from, email, "视频生成成功通知", text);
            log.info("视频生成成功邮件已发送, email={}, brand={}", email, brand);
        } catch (Exception e) {
            log.error("视频生成成功邮件发送失败, email={}", email, e);
        }
    }

    /**
     * A5 发送站内通知的同步邮件（复用品牌邮件模板样式，失败仅记录日志，不影响站内信落库）。
     */
    public void sendNotificationEmail(String email, String subject, String content) {
        if (!StringUtils.hasText(email)) {
            log.warn("用户邮箱为空，跳过通知邮件, subject={}", subject);
            return;
        }
        try {
            SysMailConfig config = mailConfigService.getEnabledConfig();
            if (config == null) {
                log.warn("邮件服务未配置，跳过通知邮件, subject={}", subject);
                return;
            }
            JavaMailSender sender = buildSender(config);
            String from = resolveFromAddress(config);
            MimeMessage message = sender.createMimeMessage();
            MimeMessageHelper helper = new MimeMessageHelper(message, true, "UTF-8");
            helper.setFrom(from);
            helper.setTo(email.trim());
            helper.setSubject(subject);
            helper.setText(buildNotificationHtml(subject, content), true);
            sender.send(message);
            log.info("通知邮件已发送, email={}, subject={}", email, subject);
        } catch (Exception e) {
            log.error("通知邮件发送失败, email={}, subject={}", email, subject, e);
        }
    }

    private String buildNotificationHtml(String subject, String content) {
        String safeContent = content == null ? "" : content.replace("\n", "<br/>");
        return "<div style=\"max-width:560px;margin:0 auto;font-family:-apple-system,BlinkMacSystemFont,'Segoe UI',Roboto,sans-serif;color:#1a1814;\">"
                + "<div style=\"padding:24px 0;border-bottom:2px solid #d4a857;\">"
                + "<h1 style=\"font-size:20px;font-weight:700;color:#1a1814;margin:0;\">MarketGen AI</h1>"
                + "<p style=\"font-size:13px;color:#9a9483;margin:4px 0 0;\">综合营销内容生成平台</p>"
                + "</div>"
                + "<div style=\"padding:24px 0;\">"
                + "<h2 style=\"font-size:18px;font-weight:600;color:#1a1814;margin:0 0 16px;\">" + subject + "</h2>"
                + "<p style=\"font-size:14px;color:#5c5648;line-height:1.7;margin:0;\">" + safeContent + "</p>"
                + "</div>"
                + "<div style=\"padding:16px 0;border-top:1px solid #ebe5d6;font-size:12px;color:#9a9483;text-align:center;\">"
                + "此邮件由系统自动发送，请勿回复。"
                + "</div>"
                + "</div>";
    }

    /**
     * 发送邮箱验证码（HTML 邮件）。
     *
     * @param email   收件邮箱
     * @param code    验证码
     * @param purpose 用途: register / reset_password
     */
    public void sendVerificationCode(String email, String code, String purpose) {
        validateMailAddress(email, "收件地址");
        SysMailConfig config = mailConfigService.getEnabledConfig();
        if (config == null) {
            throw new BusinessException(500, "邮件服务未配置");
        }
        String from = resolveFromAddress(config);
        validateMailAddress(from, "发件地址");
        String purposeText = resolvePurposeText(purpose);
        String subject = "MarketGen AI 验证码";
        String html = buildVerificationCodeHtml(code, purposeText);
        try {
            JavaMailSender sender = buildSender(config);
            MimeMessage message = sender.createMimeMessage();
            MimeMessageHelper helper = new MimeMessageHelper(message, true, "UTF-8");
            helper.setFrom(from);
            helper.setTo(email.trim());
            helper.setSubject(subject);
            helper.setText(html, true);
            sender.send(message);
            log.info("验证码邮件已发送, email={}, purpose={}", email, purpose);
        } catch (Exception e) {
            log.error("验证码邮件发送失败, email={}", email, e);
            throw new BusinessException(500, "邮件发送失败: " + e.getMessage());
        }
    }

    /**
     * 映射验证码用途到中文文案。
     */
    private String resolvePurposeText(String purpose) {
        if (purpose == null) {
            return "身份验证";
        }
        switch (purpose) {
            case "register":
                return "账号注册";
            case "reset_password":
                return "找回密码";
            default:
                return "身份验证";
        }
    }

    /**
     * 构建验证码 HTML 邮件正文。
     */
    private String buildVerificationCodeHtml(String code, String purposeText) {
        return "<div style=\"max-width:560px;margin:0 auto;font-family:-apple-system,BlinkMacSystemFont,'Segoe UI',Roboto,sans-serif;color:#1a1814;\">"
                + "<div style=\"padding:24px 0;border-bottom:2px solid #d4a857;\">"
                + "<h1 style=\"font-size:20px;font-weight:700;color:#1a1814;margin:0;\">MarketGen AI</h1>"
                + "<p style=\"font-size:13px;color:#9a9483;margin:4px 0 0;\">综合营销内容生成平台</p>"
                + "</div>"
                + "<div style=\"padding:24px 0;\">"
                + "<h2 style=\"font-size:18px;font-weight:600;color:#1a1814;margin:0 0 16px;\">验证码</h2>"
                + "<p style=\"font-size:14px;color:#5c5648;line-height:1.6;margin:0 0 20px;\">"
                + "您正在进行<span style=\"color:#d4a857;font-weight:600;\">" + purposeText + "</span>操作，验证码为："
                + "</p>"
                + "<div style=\"background:#fdfcf8;border:1px dashed #d4a857;border-radius:10px;padding:20px;text-align:center;margin:0 0 20px;\">"
                + "<span style=\"font-size:32px;font-weight:700;color:#d4a857;letter-spacing:8px;font-family:'JetBrains Mono','Courier New',monospace;\">" + code + "</span>"
                + "</div>"
                + "<p style=\"font-size:13px;color:#9a9483;line-height:1.6;margin:0;\">"
                + "验证码 5 分钟内有效，请尽快使用。如非本人操作，请忽略此邮件。"
                + "</p>"
                + "</div>"
                + "<div style=\"padding:16px 0;border-top:1px solid #ebe5d6;font-size:12px;color:#9a9483;text-align:center;\">"
                + "此邮件由系统自动发送，请勿回复。"
                + "</div>"
                + "</div>";
    }

    /**
     * 解析发件地址：优先使用 fromAddress，为空则回退到 username
     */
    private String resolveFromAddress(SysMailConfig config) {
        if (StringUtils.hasText(config.getFromAddress())) {
            return config.getFromAddress().trim();
        }
        if (StringUtils.hasText(config.getUsername())) {
            return config.getUsername().trim();
        }
        return null;
    }

    /**
     * 校验邮箱地址格式，避免 Jakarta Mail 解析失败时抛出模糊的 "Could not parse mail"
     */
    private void validateMailAddress(String address, String label) {
        if (!StringUtils.hasText(address)) {
            throw new BusinessException(label + "不能为空");
        }
        try {
            InternetAddress[] parsed = InternetAddress.parse(address.trim(), true);
            if (parsed.length == 0 || !StringUtils.hasText(parsed[0].getAddress())) {
                throw new BusinessException(label + "格式不合法: " + address);
            }
        } catch (AddressException e) {
            throw new BusinessException(label + "格式不合法: " + address + "（" + e.getMessage() + "）");
        }
    }

    private JavaMailSender buildSender(SysMailConfig config) {
        JavaMailSenderImpl sender = new JavaMailSenderImpl();
        sender.setHost(config.getHost());
        sender.setPort(config.getPort());
        sender.setUsername(config.getUsername());
        sender.setPassword(aesUtil.decrypt(config.getPassword()));
        boolean ssl = config.getUseSsl() != null && config.getUseSsl() == 1;
        Properties props = sender.getJavaMailProperties();
        props.put("mail.smtp.auth", "true");
        props.put("mail.smtp.starttls.enable", String.valueOf(!ssl));
        props.put("mail.smtp.ssl.enable", String.valueOf(ssl));
        props.put("mail.smtp.connectiontimeout", "5000");
        props.put("mail.smtp.timeout", "10000");
        props.put("mail.smtp.writetimeout", "10000");
        return sender;
    }

    private void doSend(JavaMailSender sender, String from, String to, String subject, String text) {
        SimpleMailMessage message = new SimpleMailMessage();
        message.setFrom(from);
        message.setTo(to);
        message.setSubject(subject);
        message.setText(text);
        sender.send(message);
    }
}
