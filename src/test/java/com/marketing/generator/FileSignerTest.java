package com.marketing.generator;

import com.marketing.generator.service.FileSigner;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class FileSignerTest {

    private FileSigner signer;

    @BeforeEach
    void setUp() {
        signer = new FileSigner();
        ReflectionTestUtils.setField(signer, "secret", "unit-test-secret");
    }

    @Test
    void validSignaturePasses() {
        long exp = System.currentTimeMillis() / 1000 + 600;
        String sig = signer.sign("videos/20261119/a.mp4", exp);

        assertTrue(signer.verify("videos/20261119/a.mp4", exp, sig));
    }

    @Test
    void tamperedKeyOrSignatureFails() {
        long exp = System.currentTimeMillis() / 1000 + 600;
        String sig = signer.sign("videos/a.mp4", exp);

        assertFalse(signer.verify("videos/b.mp4", exp, sig));
        assertFalse(signer.verify("videos/a.mp4", exp, sig + "x"));
    }

    @Test
    void expiredSignatureFails() {
        long exp = System.currentTimeMillis() / 1000 - 10;
        String sig = signer.sign("videos/a.mp4", exp);

        assertFalse(signer.verify("videos/a.mp4", exp, sig));
    }
}
