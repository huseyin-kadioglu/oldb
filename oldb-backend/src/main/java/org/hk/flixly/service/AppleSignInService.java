package org.hk.flixly.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.jsonwebtoken.Jwts;
import org.hk.flixly.config.SocialAuthProperties;
import org.hk.flixly.model.entity.AppleAuthCredentialEntity;
import org.hk.flixly.repository.AppleAuthCredentialRepository;
import org.hk.flixly.security.AesTokenCipher;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.RestTemplate;

import java.security.KeyFactory;
import java.security.interfaces.ECPrivateKey;
import java.security.spec.PKCS8EncodedKeySpec;
import java.time.Instant;
import java.util.Base64;
import java.util.Date;
import java.util.Optional;

/**
 * Apple authorization-code exchange and token revoke infrastructure.
 * Secrets come only from environment configuration — never from the mobile app.
 */
@Service
public class AppleSignInService {

    private static final Logger log = LoggerFactory.getLogger(AppleSignInService.class);
    private static final String TOKEN_URL = "https://appleid.apple.com/auth/token";
    private static final String REVOKE_URL = "https://appleid.apple.com/auth/revoke";

    private final SocialAuthProperties properties;
    private final AppleAuthCredentialRepository credentialRepository;
    private final ObjectMapper objectMapper;
    private final RestTemplate restTemplate = new RestTemplate();
    private final AesTokenCipher cipher;

    public AppleSignInService(
            SocialAuthProperties properties,
            AppleAuthCredentialRepository credentialRepository,
            ObjectMapper objectMapper
    ) {
        this.properties = properties;
        this.credentialRepository = credentialRepository;
        this.objectMapper = objectMapper;
        this.cipher = AesTokenCipher.fromBase64Key(properties.getApple().getTokenEncryptionKey());
    }

    public boolean isCodeExchangeConfigured() {
        SocialAuthProperties.Apple apple = properties.getApple();
        return notBlank(resolveServicesId())
                && notBlank(apple.getTeamId())
                && notBlank(apple.getKeyId())
                && notBlank(apple.getPrivateKeyPem());
    }

    public boolean canPersistRefreshTokens() {
        return cipher != null;
    }

    /**
     * Exchanges an authorization code for Apple tokens and optionally persists an encrypted refresh token.
     * Failures are logged but do not block sign-in (id_token already verified separately).
     */
    @Transactional
    public void exchangeAndStore(Long userId, String providerSubject, String authorizationCode) {
        if (authorizationCode == null || authorizationCode.isBlank()) {
            return;
        }
        if (!isCodeExchangeConfigured()) {
            log.debug("Apple code exchange skipped — server secrets not configured.");
            return;
        }
        try {
            JsonNode tokenResponse = postForm(TOKEN_URL, MapOf(
                    "client_id", resolveServicesId(),
                    "client_secret", createClientSecret(),
                    "code", authorizationCode.trim(),
                    "grant_type", "authorization_code"
            ));
            String refreshToken = text(tokenResponse, "refresh_token");
            if (refreshToken == null || cipher == null) {
                if (refreshToken != null && cipher == null) {
                    log.info("Apple refresh token received but AUTH_APPLE_TOKEN_ENCRYPTION_KEY is unset; not persisted.");
                }
                return;
            }
            Instant now = Instant.now();
            AppleAuthCredentialEntity entity = credentialRepository.findByProviderSubject(providerSubject)
                    .orElseGet(() -> AppleAuthCredentialEntity.builder()
                            .providerSubject(providerSubject)
                            .userId(userId)
                            .createdAt(now)
                            .build());
            entity.setUserId(userId);
            entity.setEncryptedRefreshToken(cipher.encryptToBase64(refreshToken));
            entity.setUpdatedAt(now);
            if (entity.getCreatedAt() == null) {
                entity.setCreatedAt(now);
            }
            credentialRepository.save(entity);
        } catch (Exception ex) {
            log.warn("Apple authorization code exchange failed for subject {}: {}", providerSubject, ex.getMessage());
        }
    }

    public enum RevokeResult {
        SUCCESS,
        NO_CREDENTIAL,
        NOT_CONFIGURED,
        FAILED
    }

    /** Compatibility wrapper. */
    @Transactional
    public boolean revokeStoredCredential(Long userId) {
        return revokeStoredCredentialDetailed(userId) == RevokeResult.SUCCESS;
    }

    /**
     * Revokes the stored Apple refresh token for account deletion.
     * Does not throw — callers decide whether to queue a retry.
     */
    @Transactional
    public RevokeResult revokeStoredCredentialDetailed(Long userId) {
        if (!isCodeExchangeConfigured() || cipher == null) {
            return RevokeResult.NOT_CONFIGURED;
        }
        Optional<AppleAuthCredentialEntity> found = credentialRepository.findByUserId(userId);
        if (found.isEmpty() || found.get().getEncryptedRefreshToken() == null) {
            return RevokeResult.NO_CREDENTIAL;
        }
        AppleAuthCredentialEntity entity = found.get();
        try {
            String refreshToken = cipher.decryptFromBase64(entity.getEncryptedRefreshToken());
            postForm(REVOKE_URL, MapOf(
                    "client_id", resolveServicesId(),
                    "client_secret", createClientSecret(),
                    "token", refreshToken,
                    "token_type_hint", "refresh_token"
            ));
            credentialRepository.delete(entity);
            return RevokeResult.SUCCESS;
        } catch (Exception ex) {
            log.warn("Apple token revoke failed for user {}: {}", userId, ex.getMessage());
            return RevokeResult.FAILED;
        }
    }

    /**
     * Retries a pending Apple revoke using an already-encrypted refresh token blob.
     */
    public RevokeResult revokeEncryptedRefreshToken(String encryptedRefreshToken) {
        if (!isCodeExchangeConfigured() || cipher == null || encryptedRefreshToken == null) {
            return RevokeResult.NOT_CONFIGURED;
        }
        try {
            String refreshToken = cipher.decryptFromBase64(encryptedRefreshToken);
            postForm(REVOKE_URL, MapOf(
                    "client_id", resolveServicesId(),
                    "client_secret", createClientSecret(),
                    "token", refreshToken,
                    "token_type_hint", "refresh_token"
            ));
            return RevokeResult.SUCCESS;
        } catch (Exception ex) {
            log.warn("Pending Apple revoke retry failed: {}", ex.getMessage());
            return RevokeResult.FAILED;
        }
    }

    String createClientSecret() throws Exception {
        SocialAuthProperties.Apple apple = properties.getApple();
        ECPrivateKey privateKey = loadPrivateKey(apple.getPrivateKeyPem());
        Instant now = Instant.now();
        return Jwts.builder()
                .header().keyId(apple.getKeyId()).and()
                .issuer(apple.getTeamId())
                .issuedAt(Date.from(now))
                .expiration(Date.from(now.plusSeconds(15777000)))
                .audience().add("https://appleid.apple.com").and()
                .subject(resolveServicesId())
                .signWith(privateKey)
                .compact();
    }

    private JsonNode postForm(String url, MultiValueMap<String, String> form) throws Exception {
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_FORM_URLENCODED);
        ResponseEntity<String> response = restTemplate.postForEntity(url, new HttpEntity<>(form, headers), String.class);
        if (!response.getStatusCode().is2xxSuccessful() || response.getBody() == null) {
            throw new IllegalStateException("Apple endpoint returned " + response.getStatusCode());
        }
        return objectMapper.readTree(response.getBody());
    }

    private String resolveServicesId() {
        SocialAuthProperties.Apple apple = properties.getApple();
        if (notBlank(apple.getServicesId())) {
            return apple.getServicesId().trim();
        }
        // Fall back to first configured audience (often the Services ID).
        String ids = apple.getClientIds();
        if (ids == null || ids.isBlank()) return "";
        return ids.split(",")[0].trim();
    }

    private static ECPrivateKey loadPrivateKey(String pem) throws Exception {
        String normalized = pem
                .replace("\\n", "\n")
                .replace("-----BEGIN PRIVATE KEY-----", "")
                .replace("-----END PRIVATE KEY-----", "")
                .replaceAll("\\s", "");
        byte[] decoded = Base64.getDecoder().decode(normalized);
        PKCS8EncodedKeySpec spec = new PKCS8EncodedKeySpec(decoded);
        return (ECPrivateKey) KeyFactory.getInstance("EC").generatePrivate(spec);
    }

    private static MultiValueMap<String, String> MapOf(String... kv) {
        MultiValueMap<String, String> map = new LinkedMultiValueMap<>();
        for (int i = 0; i + 1 < kv.length; i += 2) {
            map.add(kv[i], kv[i + 1]);
        }
        return map;
    }

    private static String text(JsonNode node, String field) {
        JsonNode value = node.get(field);
        if (value == null || value.isNull()) return null;
        String text = value.asText();
        return text == null || text.isBlank() ? null : text;
    }

    private static boolean notBlank(String value) {
        return value != null && !value.isBlank();
    }
}
