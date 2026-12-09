package com.marketing.generator.common;

import cn.hutool.crypto.symmetric.AES;
import io.swagger.v3.oas.annotations.media.Schema;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.util.Base64;

@Component
@Schema(description = "AES 加解密工具")
public class AesUtil {

    @Value("${app.crypto.aes-key}")
    private String aesKey;

    private AES aes() {
        return new AES(Base64.getDecoder().decode(aesKey));
    }

    public String encrypt(String plain) {
        return aes().encryptBase64(plain);
    }

    public String decrypt(String cipher) {
        return aes().decryptStr(cipher);
    }
}
