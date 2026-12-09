package com.marketing.generator.service;

/**
 * 邮箱验证码服务。
 * <p>
 * 提供验证码生成、发送与校验能力。验证码 5 分钟有效，60 秒频率限制，一次性使用。
 */
public interface EmailVerificationService {

    /**
     * 生成验证码并发送邮件。
     *
     * @param email   收件邮箱
     * @param purpose 用途: register / reset_password
     */
    void generateAndSend(String email, String purpose);

    /**
     * 校验验证码。
     *
     * @param email   邮箱
     * @param code    验证码
     * @param purpose 用途: register / reset_password
     * @return 校验通过返回 true，否则返回 false
     */
    boolean verify(String email, String code, String purpose);
}
