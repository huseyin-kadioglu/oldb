package org.hk.flixly.service;

import org.hk.flixly.model.UserEntity;
import org.hk.flixly.model.entity.RefreshTokenEntity;
import org.hk.flixly.repository.RefreshTokenRepository;
import org.hk.flixly.repository.UserRepository;
import org.hk.flixly.security.TokenHasher;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.UUID;

@Service
public class RefreshTokenService {

    public record IssuedRefreshToken(String rawToken, long expiresInMs, RefreshTokenEntity entity) {}

    public record RotatedSession(UserEntity user, IssuedRefreshToken refresh) {}

    private final RefreshTokenRepository refreshTokenRepository;
    private final UserRepository userRepository;
    private final long refreshExpirationMs;

    public RefreshTokenService(
            RefreshTokenRepository refreshTokenRepository,
            UserRepository userRepository,
            @Value("${security.jwt.refresh-expiration-time:2592000000}") long refreshExpirationMs
    ) {
        this.refreshTokenRepository = refreshTokenRepository;
        this.userRepository = userRepository;
        this.refreshExpirationMs = refreshExpirationMs;
    }

    public long getRefreshExpirationMs() {
        return refreshExpirationMs;
    }

    @Transactional
    public IssuedRefreshToken issue(UserEntity user) {
        return issue(user, UUID.randomUUID());
    }

    @Transactional
    public IssuedRefreshToken issue(UserEntity user, UUID familyId) {
        String raw = TokenHasher.newOpaqueToken();
        Instant now = Instant.now();
        RefreshTokenEntity entity = RefreshTokenEntity.builder()
                .userId(user.getId())
                .tokenHash(TokenHasher.sha256Hex(raw))
                .familyId(familyId)
                .createdAt(now)
                .expiresAt(now.plusMillis(refreshExpirationMs))
                .build();
        refreshTokenRepository.save(entity);
        return new IssuedRefreshToken(raw, refreshExpirationMs, entity);
    }

    /**
     * Rotates the refresh token. Reuse of an already-revoked token invalidates the family.
     */
    @Transactional
    public RotatedSession rotate(String rawRefreshToken) {
        if (rawRefreshToken == null || rawRefreshToken.isBlank()) {
            throw new BadCredentialsException("Refresh token gerekli.");
        }
        String hash = TokenHasher.sha256Hex(rawRefreshToken.trim());
        RefreshTokenEntity existing = refreshTokenRepository.findByTokenHash(hash)
                .orElseThrow(() -> new BadCredentialsException("Geçersiz oturum."));

        Instant now = Instant.now();
        if (existing.getRevokedAt() != null) {
            refreshTokenRepository.revokeFamily(existing.getFamilyId(), now);
            throw new BadCredentialsException("Oturum geçersiz kılındı. Lütfen tekrar giriş yapın.");
        }
        if (existing.getExpiresAt().isBefore(now)) {
            existing.setRevokedAt(now);
            refreshTokenRepository.save(existing);
            throw new BadCredentialsException("Oturum süresi doldu. Lütfen tekrar giriş yapın.");
        }

        UserEntity user = userRepository.findById(existing.getUserId().intValue())
                .orElseThrow(() -> new BadCredentialsException("Geçersiz oturum."));
        if (!user.isStatus()) {
            throw new BadCredentialsException("Hesap aktif değil.");
        }

        IssuedRefreshToken next = issue(user, existing.getFamilyId());
        existing.setRevokedAt(now);
        existing.setReplacedByTokenId(next.entity().getId());
        refreshTokenRepository.save(existing);
        return new RotatedSession(user, next);
    }

    @Transactional
    public void revokeRawToken(String rawRefreshToken) {
        if (rawRefreshToken == null || rawRefreshToken.isBlank()) {
            return;
        }
        refreshTokenRepository.findByTokenHash(TokenHasher.sha256Hex(rawRefreshToken.trim()))
                .ifPresent(token -> {
                    if (token.getRevokedAt() == null) {
                        token.setRevokedAt(Instant.now());
                        refreshTokenRepository.save(token);
                    }
                });
    }

    @Transactional
    public void revokeAllForUser(Long userId) {
        if (userId == null) {
            return;
        }
        refreshTokenRepository.revokeAllActiveForUser(userId, Instant.now());
    }
}
