package org.hk.flixly.service;

import org.hk.flixly.config.AuthAppProperties;
import org.hk.flixly.model.UserEntity;
import org.hk.flixly.model.entity.PasswordResetTokenEntity;
import org.hk.flixly.repository.PasswordResetTokenRepository;
import org.hk.flixly.repository.UserRepository;
import org.hk.flixly.security.TokenHasher;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class PasswordResetServiceTest {

    @Mock UserRepository userRepository;
    @Mock PasswordResetTokenRepository passwordResetTokenRepository;
    @Mock RefreshTokenService refreshTokenService;
    @Mock MailService mailService;

    private PasswordResetService service;
    private final BCryptPasswordEncoder encoder = new BCryptPasswordEncoder();

    @BeforeEach
    void setUp() {
        AuthAppProperties props = new AuthAppProperties();
        props.setPasswordResetUrlTemplate("https://app.test/reset?token={token}");
        service = new PasswordResetService(
                userRepository,
                passwordResetTokenRepository,
                refreshTokenService,
                mailService,
                props,
                encoder
        );
    }

    @Test
    void forgotPasswordNeverRevealsMissingEmail() {
        when(mailService.isConfigured()).thenReturn(true);
        when(userRepository.findByEmail("missing@example.com")).thenReturn(Optional.empty());
        String message = service.requestReset("missing@example.com");
        assertEquals(PasswordResetService.GENERIC_FORGOT_MESSAGE, message);
        verify(mailService, never()).sendHtmlEmail(any());
    }

    @Test
    void forgotPasswordWithoutSmtpDoesNotClaimSuccess() {
        when(mailService.isConfigured()).thenReturn(false);
        IllegalStateException ex = assertThrows(IllegalStateException.class,
                () -> service.requestReset("a@example.com"));
        assertTrue(ex.getMessage().contains("SMTP"));
        verify(userRepository, never()).findByEmail(any());
        verify(mailService, never()).sendHtmlEmail(any());
    }

    @Test
    void forgotPasswordSendFailureForKnownAccountIsNotSuccess() {
        when(mailService.isConfigured()).thenReturn(true);
        UserEntity user = activeUser(3L);
        when(userRepository.findByEmail("a@example.com")).thenReturn(Optional.of(user));
        when(passwordResetTokenRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));
        org.mockito.Mockito.doThrow(new RuntimeException("smtp down")).when(mailService).sendHtmlEmail(any());

        IllegalStateException ex = assertThrows(IllegalStateException.class,
                () -> service.requestReset("a@example.com"));
        assertEquals(PasswordResetService.SEND_FAILED_MESSAGE, ex.getMessage());
    }

    @Test
    void forgotPasswordSendsMailForActiveUserWithoutLeakingDifferenceInMessage() {
        when(mailService.isConfigured()).thenReturn(true);
        UserEntity user = activeUser(3L);
        when(userRepository.findByEmail("a@example.com")).thenReturn(Optional.of(user));
        when(passwordResetTokenRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        String message = service.requestReset("a@example.com");
        assertEquals(PasswordResetService.GENERIC_FORGOT_MESSAGE, message);
        verify(mailService).sendHtmlEmail(any());

        ArgumentCaptor<PasswordResetTokenEntity> captor = ArgumentCaptor.forClass(PasswordResetTokenEntity.class);
        verify(passwordResetTokenRepository).save(captor.capture());
        assertEquals(64, captor.getValue().getTokenHash().length());
    }

    @Test
    void resetPasswordUsesTokenOnceAndRevokesSessions() {
        UserEntity user = activeUser(3L);
        user.setPassword(encoder.encode("old-password"));
        PasswordResetTokenEntity token = PasswordResetTokenEntity.builder()
                .id(UUID.randomUUID())
                .userId(3L)
                .tokenHash(TokenHasher.sha256Hex("reset-raw"))
                .createdAt(Instant.now().minusSeconds(10))
                .expiresAt(Instant.now().plusSeconds(3600))
                .build();
        when(passwordResetTokenRepository.findByTokenHash(TokenHasher.sha256Hex("reset-raw")))
                .thenReturn(Optional.of(token));
        when(userRepository.findById(3)).thenReturn(Optional.of(user));

        service.resetPassword("reset-raw", "new-password-123");

        assertTrue(encoder.matches("new-password-123", user.getPassword()));
        assertTrue(token.getUsedAt() != null);
        verify(refreshTokenService).revokeAllForUser(3L);
        assertThrows(IllegalArgumentException.class, () -> {
            token.setUsedAt(Instant.now());
            service.resetPassword("reset-raw", "another-password");
        });
    }

    private static UserEntity activeUser(Long id) {
        UserEntity user = new UserEntity();
        user.setId(id);
        user.setEmail("a@example.com");
        user.setFullName("Ada");
        user.setUsername("ada");
        user.setStatus(true);
        return user;
    }
}
