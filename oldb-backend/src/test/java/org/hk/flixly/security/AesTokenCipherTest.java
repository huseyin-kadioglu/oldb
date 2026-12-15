package org.hk.flixly.security;

import org.junit.jupiter.api.Test;

import java.util.Base64;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;

class AesTokenCipherTest {

    @Test
    void roundTripsEncryptedTokens() {
        byte[] key = new byte[32];
        for (int i = 0; i < key.length; i++) key[i] = (byte) i;
        AesTokenCipher cipher = new AesTokenCipher(key);
        String encrypted = cipher.encryptToBase64("apple-refresh-token");
        assertNotEquals("apple-refresh-token", encrypted);
        assertEquals("apple-refresh-token", cipher.decryptFromBase64(encrypted));
        AesTokenCipher fromEnv = AesTokenCipher.fromBase64Key(Base64.getEncoder().encodeToString(key));
        assertEquals("apple-refresh-token", fromEnv.decryptFromBase64(encrypted));
    }
}
