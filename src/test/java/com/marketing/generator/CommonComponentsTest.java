package com.marketing.generator;

import com.marketing.generator.common.AesUtil;
import com.marketing.generator.common.Result;
import com.marketing.generator.security.JwtUtil;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class CommonComponentsTest {

    private static final String JWT_SECRET = "ZmFrZS1qd3Qtc2VjcmV0LWtleS1mb3ItbWFya2V0aW5nLWNvbnRlbnQtZ2VuZXJhdG9y";
    private static final String AES_KEY = "ZmFrZS1hZXMta2V5MTIzNA==";

    private JwtUtil newJwtUtil() {
        JwtUtil util = new JwtUtil();
        ReflectionTestUtils.setField(util, "secret", JWT_SECRET);
        ReflectionTestUtils.setField(util, "expire", 86400000L);
        return util;
    }

    private AesUtil newAesUtil() {
        AesUtil util = new AesUtil();
        ReflectionTestUtils.setField(util, "aesKey", AES_KEY);
        return util;
    }

    @Test
    void testJwt() {
        JwtUtil jwtUtil = newJwtUtil();
        List<String> permissions = List.of("xiaohongshu_text");

        String token = jwtUtil.generate(1L, "ADMIN", permissions);
        assertNotNull(token);

        assertEquals(1L, jwtUtil.getUserId(token));
        assertEquals("ADMIN", jwtUtil.getRole(token));
        assertEquals(permissions, jwtUtil.getPermissions(token));

        assertTrue(jwtUtil.validate(token));

        String tampered = token.substring(0, token.length() - 5) + "XXXXX";
        assertFalse(jwtUtil.validate(tampered));
    }

    @Test
    void testAes() {
        AesUtil aesUtil = newAesUtil();
        String cipher = aesUtil.encrypt("hello");
        assertNotNull(cipher);
        assertNotEquals("hello", cipher);
        assertEquals("hello", aesUtil.decrypt(cipher));
    }

    @Test
    void testResult() {
        Result<String> result = Result.success("x");
        assertEquals("x", result.getData());
    }
}
