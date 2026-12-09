package com.marketing.generator.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.marketing.generator.common.BusinessException;
import com.marketing.generator.entity.EmailVerificationCode;
import com.marketing.generator.mapper.EmailVerificationMapper;
import com.marketing.generator.service.EmailVerificationService;
import com.marketing.generator.service.MailService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.concurrent.ThreadLocalRandom;

/**
 * 邮箱验证码服务实现。
 * <p>
 * 验证码 6 位数字，5 分钟有效；同一邮箱+用途 60 秒内不可重复发送；校验通过后标记一次性使用。
 */
@Service
public class EmailVerificationServiceImpl
        extends ServiceImpl<EmailVerificationMapper, EmailVerificationCode>
        implements EmailVerificationService {

    private static final Logger log = LoggerFactory.getLogger(EmailVerificationServiceImpl.class);

    /** 频率限制：同一 email+purpose 两次发送的最小间隔（秒） */
    private static final long RESEND_INTERVAL_SECONDS = 60L;

    /** 验证码有效期（分钟） */
    private static final long EXPIRE_MINUTES = 5L;

    private final MailService mailService;

    public EmailVerificationServiceImpl(MailService mailService) {
        this.mailService = mailService;
    }

    @Override
    public void generateAndSend(String email, String purpose) {
        if (email == null || email.trim().isEmpty()) {
            throw new BusinessException(400, "邮箱地址不能为空");
        }
        String normalizedEmail = email.trim();

        // 60 秒频率限制：查询该 email+purpose 最近一条记录的 create_time
        LambdaQueryWrapper<EmailVerificationCode> recentWrapper = new LambdaQueryWrapper<>();
        recentWrapper.eq(EmailVerificationCode::getEmail, normalizedEmail)
                .eq(EmailVerificationCode::getPurpose, purpose)
                .orderByDesc(EmailVerificationCode::getCreateTime)
                .last("limit 1");
        EmailVerificationCode latest = baseMapper.selectOne(recentWrapper);
        if (latest != null && latest.getCreateTime() != null) {
            long elapsedSeconds = Duration.between(latest.getCreateTime(), LocalDateTime.now()).getSeconds();
            if (elapsedSeconds < RESEND_INTERVAL_SECONDS) {
                throw new BusinessException(429, "验证码已发送，请 60 秒后重试");
            }
        }

        // 生成 6 位数字验证码
        String code = String.valueOf(ThreadLocalRandom.current().nextInt(100000, 1000000));
        LocalDateTime now = LocalDateTime.now();
        LocalDateTime expireAt = now.plusMinutes(EXPIRE_MINUTES);

        EmailVerificationCode record = new EmailVerificationCode();
        record.setEmail(normalizedEmail);
        record.setCode(code);
        record.setPurpose(purpose);
        record.setExpireAt(expireAt);
        record.setUsed(0);
        record.setCreateTime(now);
        baseMapper.insert(record);

        try {
            mailService.sendVerificationCode(normalizedEmail, code, purpose);
            log.info("验证码邮件发送成功, email={}, purpose={}", normalizedEmail, purpose);
        } catch (Exception e) {
            // 邮件发送失败，删除刚插入的记录以保持一致性
            log.error("验证码邮件发送失败，回滚验证码记录, email={}", normalizedEmail, e);
            baseMapper.deleteById(record.getId());
            throw e;
        }
    }

    @Override
    public boolean verify(String email, String code, String purpose) {
        if (email == null || code == null || purpose == null) {
            return false;
        }
        // 查询 email+purpose 下 used=0 且未过期的记录，按 createTime 降序取最新一条
        LambdaQueryWrapper<EmailVerificationCode> wrapper = new LambdaQueryWrapper<>();
        wrapper.eq(EmailVerificationCode::getEmail, email.trim())
                .eq(EmailVerificationCode::getPurpose, purpose)
                .eq(EmailVerificationCode::getUsed, 0)
                .gt(EmailVerificationCode::getExpireAt, LocalDateTime.now())
                .orderByDesc(EmailVerificationCode::getCreateTime)
                .last("limit 1");
        EmailVerificationCode record = baseMapper.selectOne(wrapper);
        if (record == null) {
            return false;
        }
        if (!code.equals(record.getCode())) {
            return false;
        }
        // 标记为已使用
        LambdaUpdateWrapper<EmailVerificationCode> updateWrapper = new LambdaUpdateWrapper<>();
        updateWrapper.eq(EmailVerificationCode::getId, record.getId())
                .set(EmailVerificationCode::getUsed, 1);
        baseMapper.update(null, updateWrapper);
        return true;
    }
}
