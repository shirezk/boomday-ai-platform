package com.marketing.generator.security;

import dev.samstevens.totp.code.DefaultCodeGenerator;
import dev.samstevens.totp.code.HashingAlgorithm;
import dev.samstevens.totp.exceptions.QrGenerationException;
import dev.samstevens.totp.qr.QrData;
import dev.samstevens.totp.qr.ZxingPngQrGenerator;
import dev.samstevens.totp.secret.DefaultSecretGenerator;
import dev.samstevens.totp.secret.SecretGenerator;
import dev.samstevens.totp.time.SystemTimeProvider;
import org.springframework.stereotype.Component;

import java.util.Base64;

@Component
public class TotpUtil {

    private final SecretGenerator secretGenerator = new DefaultSecretGenerator();
    private final DefaultCodeGenerator codeGenerator;
    private final SystemTimeProvider timeProvider = new SystemTimeProvider();
    private static final int TIME_PERIOD = 30;
    private static final int ALLOWED_TIME_DRIFT = 1;

    public TotpUtil() {
        try {
            this.codeGenerator = new DefaultCodeGenerator(HashingAlgorithm.SHA1);
        } catch (Exception e) {
            throw new RuntimeException("TOTP code generator init failed", e);
        }
    }

    public String generateSecret() {
        return secretGenerator.generate();
    }

    public String generateQrCodeDataUrl(String secret, String issuer, String account) {
        QrData data = new QrData.Builder()
                .label(account)
                .secret(secret)
                .issuer(issuer)
                .algorithm(HashingAlgorithm.SHA1)
                .digits(6)
                .period(TIME_PERIOD)
                .build();
        try {
            ZxingPngQrGenerator qrGenerator = new ZxingPngQrGenerator();
            byte[] imageData = qrGenerator.generate(data);
            String base64 = Base64.getEncoder().encodeToString(imageData);
            return "data:image/png;base64," + base64;
        } catch (QrGenerationException e) {
            throw new RuntimeException("QR code generation failed", e);
        }
    }

    public String getOtpAuthUrl(String secret, String issuer, String account) {
        return String.format("otpauth://totp/%s:%s?secret=%s&issuer=%s&algorithm=SHA1&digits=6&period=30",
                issuer, account, secret, issuer);
    }

    public boolean verify(String secret, String code) {
        if (secret == null || secret.isBlank() || code == null || code.isBlank()) {
            return false;
        }
        try {
            long currentBucket = timeProvider.getTime() / TIME_PERIOD;
            for (int i = -ALLOWED_TIME_DRIFT; i <= ALLOWED_TIME_DRIFT; i++) {
                String expected = codeGenerator.generate(secret, currentBucket + i);
                if (expected.equals(code)) {
                    return true;
                }
            }
            return false;
        } catch (Exception e) {
            return false;
        }
    }
}
