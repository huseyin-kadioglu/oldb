package org.hk.flixly.security;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestTemplate;

import java.math.BigInteger;
import java.security.KeyFactory;
import java.security.PublicKey;
import java.security.interfaces.RSAPublicKey;
import java.security.spec.RSAPublicKeySpec;
import java.util.Base64;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Caches JWKS public keys for Google / Apple identity-token signature verification.
 */
@Component
public class JwksKeyCache {

    private static final long TTL_MS = 3_600_000L;

    private final ObjectMapper objectMapper;
    private final RestTemplate restTemplate = new RestTemplate();
    private final ConcurrentHashMap<String, CacheEntry> caches = new ConcurrentHashMap<>();

    public JwksKeyCache(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    public PublicKey getKey(String jwksUrl, String kid) {
        if (kid == null || kid.isBlank()) {
            throw new IllegalArgumentException("Jeton başlığında kid eksik.");
        }
        Map<String, PublicKey> keys = ensure(jwksUrl);
        PublicKey key = keys.get(kid);
        if (key == null) {
            caches.remove(jwksUrl);
            keys = ensure(jwksUrl);
            key = keys.get(kid);
        }
        if (key == null) {
            throw new IllegalArgumentException("İmza anahtarı bulunamadı.");
        }
        return key;
    }

    /** Test / override hook. */
    public void putKeys(String jwksUrl, Map<String, PublicKey> keys) {
        caches.put(jwksUrl, new CacheEntry(Map.copyOf(keys), System.currentTimeMillis()));
    }

    public void clear() {
        caches.clear();
    }

    private Map<String, PublicKey> ensure(String jwksUrl) {
        CacheEntry existing = caches.get(jwksUrl);
        if (existing != null && System.currentTimeMillis() - existing.loadedAtMs < TTL_MS) {
            return existing.keys;
        }
        synchronized (this) {
            existing = caches.get(jwksUrl);
            if (existing != null && System.currentTimeMillis() - existing.loadedAtMs < TTL_MS) {
                return existing.keys;
            }
            try {
                String body = restTemplate.getForObject(jwksUrl, String.class);
                JsonNode keyNodes = objectMapper.readTree(body).path("keys");
                Map<String, PublicKey> next = new HashMap<>();
                for (JsonNode keyNode : keyNodes) {
                    String kid = text(keyNode, "kid");
                    String n = text(keyNode, "n");
                    String e = text(keyNode, "e");
                    if (kid == null || n == null || e == null) continue;
                    byte[] modulus = Base64.getUrlDecoder().decode(n);
                    byte[] exponent = Base64.getUrlDecoder().decode(e);
                    RSAPublicKeySpec spec = new RSAPublicKeySpec(
                            new BigInteger(1, modulus),
                            new BigInteger(1, exponent)
                    );
                    RSAPublicKey key = (RSAPublicKey) KeyFactory.getInstance("RSA").generatePublic(spec);
                    next.put(kid, key);
                }
                CacheEntry entry = new CacheEntry(Map.copyOf(next), System.currentTimeMillis());
                caches.put(jwksUrl, entry);
                return entry.keys;
            } catch (IllegalArgumentException ex) {
                throw ex;
            } catch (Exception ex) {
                throw new IllegalArgumentException("JWKS anahtarları yüklenemedi.", ex);
            }
        }
    }

    private static String text(JsonNode node, String field) {
        JsonNode value = node.get(field);
        if (value == null || value.isNull()) return null;
        String text = value.asText();
        return text == null || text.isBlank() ? null : text;
    }

    private record CacheEntry(Map<String, PublicKey> keys, long loadedAtMs) {}
}
