package org.hk.flixly.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.ExpiredJwtException;
import io.jsonwebtoken.Jwts;
import org.hk.flixly.config.SocialAuthProperties;
import org.hk.flixly.security.JwksKeyCache;
import org.hk.flixly.security.TokenHasher;
import org.springframework.stereotype.Service;

import java.security.PublicKey;
import java.security.interfaces.RSAPublicKey;
import java.util.Arrays;
import java.util.Base64;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Collectors;

@Service
public class SocialTokenVerifier {

    public static final String GOOGLE_JWKS = "https://www.googleapis.com/oauth2/v3/certs";
    public static final String APPLE_JWKS = "https://appleid.apple.com/auth/keys";

    public record VerifiedIdentity(
            String provider,
            String subject,
            String email,
            String fullName,
            String avatarUrl
    ) {}

    private final ObjectMapper objectMapper;
    private final JwksKeyCache jwksKeyCache;
    private final Set<String> googleClientIds;
    private final Set<String> appleClientIds;
    private final boolean googleEnabled;
    private final boolean appleEnabled;

    public SocialTokenVerifier(
            ObjectMapper objectMapper,
            JwksKeyCache jwksKeyCache,
            SocialAuthProperties properties
    ) {
        this.objectMapper = objectMapper;
        this.jwksKeyCache = jwksKeyCache;
        this.googleClientIds = split(properties.getGoogle().getClientIds());
        this.appleClientIds = split(properties.getApple().getClientIds());
        this.googleEnabled = properties.getGoogle().isEnabled() && !this.googleClientIds.isEmpty();
        this.appleEnabled = properties.getApple().isEnabled() && !this.appleClientIds.isEmpty();
    }

    public boolean isGoogleEnabled() {
        return googleEnabled;
    }

    public boolean isAppleEnabled() {
        return appleEnabled;
    }

    public VerifiedIdentity verify(String provider, String idToken) {
        return verify(provider, idToken, null);
    }

    public VerifiedIdentity verify(String provider, String idToken, String nonce) {
        if (provider == null || idToken == null || idToken.isBlank()) {
            throw new IllegalArgumentException("Sağlayıcı jetonu eksik.");
        }
        String normalized = provider.trim().toUpperCase(Locale.ROOT);
        return switch (normalized) {
            case "GOOGLE" -> verifyGoogle(idToken, nonce);
            case "APPLE" -> verifyApple(idToken, nonce);
            default -> throw new IllegalArgumentException("Desteklenmeyen giriş sağlayıcısı.");
        };
    }

    private VerifiedIdentity verifyGoogle(String idToken, String nonce) {
        if (!googleEnabled) {
            throw new IllegalStateException("Google girişi yapılandırılmamış.");
        }
        try {
            Claims claims = parseSignedClaims(idToken, GOOGLE_JWKS);
            String iss = claims.getIssuer();
            if (!"https://accounts.google.com".equals(iss) && !"accounts.google.com".equals(iss)) {
                throw new IllegalArgumentException("Google jetonu geçersiz (issuer).");
            }
            requireAudience(claims, googleClientIds, "Google");
            requireNotExpired(claims);
            verifyNonceIfPresent(claims, nonce, false);

            String subject = claims.getSubject();
            if (subject == null || subject.isBlank()) {
                throw new IllegalArgumentException("Google kimliği okunamadı.");
            }
            String email = stringClaim(claims, "email");
            if (email == null || email.isBlank() || !emailVerified(claims)) {
                throw new IllegalArgumentException("Google hesabında doğrulanmış e-posta gerekli.");
            }
            String name = firstNonBlank(stringClaim(claims, "name"), email);
            return new VerifiedIdentity(
                    "GOOGLE",
                    subject,
                    email.toLowerCase(Locale.ROOT),
                    name,
                    stringClaim(claims, "picture")
            );
        } catch (ExpiredJwtException ex) {
            throw new IllegalArgumentException("Google jetonunun süresi dolmuş.");
        } catch (IllegalArgumentException | IllegalStateException ex) {
            throw ex;
        } catch (Exception ex) {
            throw new IllegalArgumentException("Google jetonu doğrulanamadı.", ex);
        }
    }

    private VerifiedIdentity verifyApple(String idToken, String nonce) {
        if (!appleEnabled) {
            throw new IllegalStateException("Apple girişi yapılandırılmamış.");
        }
        try {
            Claims claims = parseSignedClaims(idToken, APPLE_JWKS);
            if (!"https://appleid.apple.com".equals(claims.getIssuer())) {
                throw new IllegalArgumentException("Apple jetonu geçersiz (issuer).");
            }
            requireAudience(claims, appleClientIds, "Apple");
            requireNotExpired(claims);
            // Apple stores SHA-256(nonce) in the token when a nonce was supplied by the client.
            verifyNonceIfPresent(claims, nonce, true);

            String subject = claims.getSubject();
            if (subject == null || subject.isBlank()) {
                throw new IllegalArgumentException("Apple kimliği okunamadı.");
            }
            String email = stringClaim(claims, "email");
            // Hide My Email: private relay addresses are valid; name is not in the JWT.
            return new VerifiedIdentity(
                    "APPLE",
                    subject,
                    email == null ? null : email.toLowerCase(Locale.ROOT),
                    null,
                    null
            );
        } catch (ExpiredJwtException ex) {
            throw new IllegalArgumentException("Apple jetonunun süresi dolmuş.");
        } catch (IllegalArgumentException | IllegalStateException ex) {
            throw ex;
        } catch (Exception ex) {
            throw new IllegalArgumentException("Apple jetonu doğrulanamadı.", ex);
        }
    }

    private Claims parseSignedClaims(String idToken, String jwksUrl) throws Exception {
        String[] parts = idToken.split("\\.");
        if (parts.length < 2) {
            throw new IllegalArgumentException("Kimlik jetonu geçersiz.");
        }
        JsonNode header = objectMapper.readTree(Base64.getUrlDecoder().decode(parts[0]));
        String kid = header.path("kid").asText(null);
        PublicKey key = jwksKeyCache.getKey(jwksUrl, kid);
        return Jwts.parser()
                .verifyWith((RSAPublicKey) key)
                .build()
                .parseSignedClaims(idToken)
                .getPayload();
    }

    private static void requireAudience(Claims claims, Set<String> allowed, String providerLabel) {
        boolean ok = false;
        if (claims.getAudience() != null) {
            ok = claims.getAudience().stream().anyMatch(allowed::contains);
        }
        if (!ok) {
            // Some tokens put aud as a single string claim readable via get("aud")
            Object aud = claims.get("aud");
            if (aud instanceof String s) {
                ok = allowed.contains(s);
            }
        }
        if (!ok) {
            throw new IllegalArgumentException(providerLabel + " jetonu bu uygulama için geçerli değil.");
        }
    }

    private static void requireNotExpired(Claims claims) {
        if (claims.getExpiration() == null || claims.getExpiration().getTime() < System.currentTimeMillis()) {
            throw new IllegalArgumentException("Kimlik jetonunun süresi dolmuş.");
        }
    }

    private static void verifyNonceIfPresent(Claims claims, String clientNonce, boolean appleSha256) {
        String tokenNonce = stringClaim(claims, "nonce");
        if (clientNonce == null || clientNonce.isBlank()) {
            return;
        }
        if (tokenNonce == null || tokenNonce.isBlank()) {
            throw new IllegalArgumentException("Kimlik jetonunda nonce bulunamadı.");
        }
        if (!appleSha256) {
            if (!clientNonce.equals(tokenNonce)) {
                throw new IllegalArgumentException("Kimlik jetonu nonce doğrulaması başarısız.");
            }
            return;
        }
        // Apple hashes the client nonce (SHA-256) before embedding it.
        String hex = TokenHasher.sha256Hex(clientNonce);
        try {
            byte[] digest = hexStringToBytes(hex);
            String b64Url = Base64.getUrlEncoder().withoutPadding().encodeToString(digest);
            String b64 = Base64.getEncoder().encodeToString(digest);
            if (hex.equalsIgnoreCase(tokenNonce)
                    || b64Url.equals(tokenNonce)
                    || b64.equals(tokenNonce)
                    || clientNonce.equals(tokenNonce)) {
                return;
            }
        } catch (Exception ignored) {
            // fall through
        }
        throw new IllegalArgumentException("Kimlik jetonu nonce doğrulaması başarısız.");
    }

    private static byte[] hexStringToBytes(String hex) {
        int len = hex.length();
        byte[] data = new byte[len / 2];
        for (int i = 0; i < len; i += 2) {
            data[i / 2] = (byte) ((Character.digit(hex.charAt(i), 16) << 4)
                    + Character.digit(hex.charAt(i + 1), 16));
        }
        return data;
    }

    private static boolean emailVerified(Claims claims) {
        Object value = claims.get("email_verified");
        if (value instanceof Boolean b) return b;
        if (value instanceof String s) return "true".equalsIgnoreCase(s);
        return false;
    }

    private static String stringClaim(Claims claims, String name) {
        Object value = claims.get(name);
        if (value == null) return null;
        String text = String.valueOf(value);
        return text.isBlank() || "null".equals(text) ? null : text;
    }

    private static Set<String> split(String raw) {
        if (raw == null || raw.isBlank()) return Set.of();
        return Arrays.stream(raw.split(","))
                .map(String::trim)
                .filter(s -> !s.isEmpty())
                .collect(Collectors.toUnmodifiableSet());
    }

    private static String firstNonBlank(String... values) {
        for (String value : values) {
            if (value != null && !value.isBlank()) return value;
        }
        return null;
    }
}
