package com.lingxi.common;

import com.lingxi.security.ChannelKeyCipher;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ChannelKeyCipherTest {

    private static final String SECRET = "0123456789abcdef0123456789abcdef";

    private final ChannelKeyCipher cipher = new ChannelKeyCipher(SECRET);

    @Test
    void encryptThenDecryptReturnsOriginalKey() {
        String plain = "sk-lingxi-test-1234567890";

        String encrypted = cipher.encrypt(plain);

        assertNotEquals(plain, encrypted);
        assertEquals(plain, cipher.decrypt(encrypted));
        assertTrue(cipher.preview(plain).startsWith("sk-l"));
        assertTrue(cipher.preview(plain).endsWith("7890"));
    }

    @Test
    void samePlainTextProducesDifferentCipherText() {
        String plain = "sk-lingxi-test-1234567890";

        assertNotEquals(cipher.encrypt(plain), cipher.encrypt(plain));
    }

    @Test
    void tamperedCipherTextIsRejected() {
        String encrypted = cipher.encrypt("sk-lingxi-test-1234567890");
        String tampered = encrypted.substring(0, encrypted.length() - 2) + "AA";

        assertThrows(BusinessException.class, () -> cipher.decrypt(tampered));
    }
}
