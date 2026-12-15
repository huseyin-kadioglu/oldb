package org.hk.flixly.service;

import org.hk.flixly.model.UserEntity;
import org.hk.flixly.model.entity.RefreshTokenEntity;
import org.hk.flixly.repository.RefreshTokenRepository;
import org.hk.flixly.repository.UserRepository;
import org.hk.flixly.security.TokenHasher;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.authentication.BadCredentialsException;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class RefreshTokenServiceTest {

    @Mock RefreshTokenRepository refreshTokenRepository;
    @Mock UserRepository userRepository;

    private RefreshTokenService service;

    @BeforeEach
    void setUp() {
        service = new RefreshTokenService(refreshTokenRepository, userRepository, 3_600_000L);
        lenient().when(refreshTokenRepository.save(any(RefreshTokenEntity.class))).thenAnswer(inv -> {
            RefreshTokenEntity e = inv.getArgument(0);
            if (e.getId() == null) {
                e.setId(UUID.randomUUID());
            }
            return e;
        });
    }

    @Test
    void issuePersistsHashNotPlaintext() {
        UserEntity user = activeUser(7L);
        RefreshTokenService.IssuedRefreshToken issued = service.issue(user);

        ArgumentCaptor<RefreshTokenEntity> captor = ArgumentCaptor.forClass(RefreshTokenEntity.class);
        verify(refreshTokenRepository).save(captor.capture());
        RefreshTokenEntity saved = captor.getValue();
        assertEquals(TokenHasher.sha256Hex(issued.rawToken()), saved.getTokenHash());
        assertNotNull(saved.getFamilyId());
    }

    @Test
    void rotateIssuesNewTokenAndRevokesOld() {
        UserEntity user = activeUser(7L);
        UUID family = UUID.randomUUID();
        RefreshTokenEntity existing = RefreshTokenEntity.builder()
                .id(UUID.randomUUID())
                .userId(7L)
                .tokenHash(TokenHasher.sha256Hex("old-raw"))
                .familyId(family)
                .createdAt(Instant.now().minusSeconds(60))
                .expiresAt(Instant.now().plusSeconds(3600))
                .build();
        when(refreshTokenRepository.findByTokenHash(TokenHasher.sha256Hex("old-raw")))
                .thenReturn(Optional.of(existing));
        when(userRepository.findById(7)).thenReturn(Optional.of(user));

        RefreshTokenService.RotatedSession rotated = service.rotate("old-raw");

        assertEquals(user, rotated.user());
        assertNotNull(rotated.refresh().rawToken());
        assertNotNull(existing.getRevokedAt());
        assertEquals(rotated.refresh().entity().getId(), existing.getReplacedByTokenId());
    }

    @Test
    void reuseOfRevokedTokenRevokesFamily() {
        UUID family = UUID.randomUUID();
        RefreshTokenEntity revoked = RefreshTokenEntity.builder()
                .id(UUID.randomUUID())
                .userId(7L)
                .tokenHash(TokenHasher.sha256Hex("stolen"))
                .familyId(family)
                .createdAt(Instant.now().minusSeconds(120))
                .expiresAt(Instant.now().plusSeconds(3600))
                .revokedAt(Instant.now().minusSeconds(30))
                .build();
        when(refreshTokenRepository.findByTokenHash(TokenHasher.sha256Hex("stolen")))
                .thenReturn(Optional.of(revoked));

        assertThrows(BadCredentialsException.class, () -> service.rotate("stolen"));
        verify(refreshTokenRepository).revokeFamily(eq(family), any());
        verify(userRepository, never()).findById(any());
    }

    @Test
    void expiredTokenCannotRotate() {
        RefreshTokenEntity expired = RefreshTokenEntity.builder()
                .id(UUID.randomUUID())
                .userId(7L)
                .tokenHash(TokenHasher.sha256Hex("expired"))
                .familyId(UUID.randomUUID())
                .createdAt(Instant.now().minusSeconds(7200))
                .expiresAt(Instant.now().minusSeconds(10))
                .build();
        when(refreshTokenRepository.findByTokenHash(TokenHasher.sha256Hex("expired")))
                .thenReturn(Optional.of(expired));

        assertThrows(BadCredentialsException.class, () -> service.rotate("expired"));
    }

    private static UserEntity activeUser(Long id) {
        UserEntity user = new UserEntity();
        user.setId(id);
        user.setEmail("u@example.com");
        user.setUsername("user");
        user.setStatus(true);
        user.setRole("USER");
        return user;
    }
}
