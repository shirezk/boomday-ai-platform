package com.marketing.generator.service;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Base64;

/**
 * 媒体签名 URL 生成/校验（HMAC-SHA256）。
 */
@Component
public class FileSigner {

    @Value("${app.file.signing-secret:marketgen-local-file-secret}")
    private String secret;

    public String sign(String objectKey, long expiresAtEpochSeconds) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            byte[] digest = mac.doFinal((objectKey + "|" + expiresAtEpochSeconds)
                    .getBytes(StandardCharsets.UTF_8));
            return Base64.getUrlEncoder().withoutPadding().encodeToString(digest);
        } catch (Exception e) {
            throw new IllegalStateException("生成媒体签名失败", e);
        }
    }

    public boolean verify(String objectKey, long expiresAtEpochSeconds, String signature) {
        if (objectKey == null || signature == null) {
            return false;
        }
        if (expiresAtEpochSeconds < System.currentTimeMillis() / 1000) {
            return false;
        }
        String expected = sign(objectKey, expiresAtEpochSeconds);
        return MessageDigest.isEqual(expected.getBytes(StandardCharsets.UTF_8),
                signature.getBytes(StandardCharsets.UTF_8));
    }
}
