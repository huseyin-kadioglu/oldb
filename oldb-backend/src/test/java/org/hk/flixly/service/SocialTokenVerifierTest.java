package org.hk.flixly.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import io.jsonwebtoken.Jwts;
import org.hk.flixly.config.SocialAuthProperties;
import org.hk.flixly.security.JwksKeyCache;
import org.hk.flixly.security.TokenHasher;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.interfaces.RSAPublicKey;
import java.time.Instant;
import java.util.Date;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SocialTokenVerifierTest {

    private static final String GOOGLE_AUD = "oldb.apps.googleusercontent.com";
    private static final String APPLE_AUD = "com.oldb.mobile";

    private KeyPair keyPair;
    private JwksKeyCache jwksKeyCache;
    private SocialTokenVerifier verifier;

    @BeforeEach
    void setUp() throws Exception {
        KeyPairGenerator generator = KeyPairGenerator.getInstance("RSA");
        generator.initialize(2048);
        keyPair = generator.generateKeyPair();

        SocialAuthProperties properties = new SocialAuthProperties();
        properties.getGoogle().setEnabled(true);
        properties.getGoogle().setClientIds(GOOGLE_AUD);
        properties.getApple().setEnabled(true);
        properties.getApple().setClientIds(APPLE_AUD);

        jwksKeyCache = new JwksKeyCache(new ObjectMapper());
        jwksKeyCache.putKeys(SocialTokenVerifier.GOOGLE_JWKS, Map.of("kid-1", (RSAPublicKey) keyPair.getPublic()));
        jwksKeyCache.putKeys(SocialTokenVerifier.APPLE_JWKS, Map.of("kid-1", (RSAPublicKey) keyPair.getPublic()));
        verifier = new SocialTokenVerifier(new ObjectMapper(), jwksKeyCache, properties);
    }

    @Test
    void acceptsValidGoogleToken() {
        String token = googleToken(Instant.now().plusSeconds(600), GOOGLE_AUD, "https://accounts.google.com", null);
        SocialTokenVerifier.VerifiedIdentity identity = verifier.verify("GOOGLE", token);
        assertEquals("sub-google", identity.subject());
        assertEquals("reader@example.com", identity.email());
    }

    @Test
    void rejectsExpiredGoogleToken() {
        String token = googleToken(Instant.now().minusSeconds(30), GOOGLE_AUD, "https://accounts.google.com", null);
        IllegalArgumentException ex = assertThrows(IllegalArgumentException.class,
                () -> verifier.verify("GOOGLE", token));
        assertTrue(ex.getMessage().toLowerCase().contains("süre") || ex.getMessage().toLowerCase().contains("dol"));
    }

    @Test
    void rejectsWrongAudience() {
        String token = googleToken(Instant.now().plusSeconds(600), "other.apps.googleusercontent.com",
                "https://accounts.google.com", null);
        assertThrows(IllegalArgumentException.class, () -> verifier.verify("GOOGLE", token));
    }

    @Test
    void rejectsWrongIssuer() {
        String token = googleToken(Instant.now().plusSeconds(600), GOOGLE_AUD, "https://evil.example", null);
        assertThrows(IllegalArgumentException.class, () -> verifier.verify("GOOGLE", token));
    }

    @Test
    void verifiesAppleNonce() {
        String nonce = "client-nonce-value";
        String token = appleToken(Instant.now().plusSeconds(600), TokenHasher.sha256Hex(nonce));
        SocialTokenVerifier.VerifiedIdentity identity = verifier.verify("APPLE", token, nonce);
        assertEquals("sub-apple", identity.subject());
    }

    @Test
    void rejectsAppleNonceMismatch() {
        String token = appleToken(Instant.now().plusSeconds(600), TokenHasher.sha256Hex("expected"));
        assertThrows(IllegalArgumentException.class, () -> verifier.verify("APPLE", token, "other"));
    }

    private String googleToken(Instant exp, String aud, String iss, String nonce) {
        var builder = Jwts.builder()
                .header().keyId("kid-1").and()
                .issuer(iss)
                .subject("sub-google")
                .audience().add(aud).and()
                .expiration(Date.from(exp))
                .issuedAt(Date.from(Instant.now().minusSeconds(5)))
                .claim("email", "reader@example.com")
                .claim("email_verified", true)
                .claim("name", "Reader");
        if (nonce != null) {
            builder.claim("nonce", nonce);
        }
        return builder.signWith(keyPair.getPrivate()).compact();
    }

    private String appleToken(Instant exp, String nonceClaim) {
        return Jwts.builder()
                .header().keyId("kid-1").and()
                .issuer("https://appleid.apple.com")
                .subject("sub-apple")
                .audience().add(APPLE_AUD).and()
                .expiration(Date.from(exp))
                .issuedAt(Date.from(Instant.now().minusSeconds(5)))
                .claim("email", "hide@privaterelay.appleid.com")
                .claim("nonce", nonceClaim)
                .signWith(keyPair.getPrivate())
                .compact();
    }
}
