package org.hk.flixly.security;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TokenHasherTest {

    @Test
    void hashesAreDeterministicAndOpaqueTokensDiffer() {
        String a = TokenHasher.newOpaqueToken();
        String b = TokenHasher.newOpaqueToken();
        assertNotEquals(a, b);
        assertEquals(64, TokenHasher.sha256Hex(a).length());
        assertEquals(TokenHasher.sha256Hex(a), TokenHasher.sha256Hex(a));
        assertTrue(TokenHasher.sha256Hex(a).matches("[0-9a-f]{64}"));
    }
}
