package org.hk.flixly.service;

import org.hk.flixly.config.AuthAppProperties;
import org.hk.flixly.exception.SignupConflictException;
import org.hk.flixly.model.LoginResponse;
import org.hk.flixly.model.SocialLoginRequest;
import org.hk.flixly.model.UserEntity;
import org.hk.flixly.model.entity.RefreshTokenEntity;
import org.hk.flixly.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;

import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AuthenticationServiceSocialTest {

    @Mock UserRepository userRepository;
    @Mock AuthenticationManager authenticationManager;
    @Mock MailService mailService;
    @Mock SocialTokenVerifier socialTokenVerifier;
    @Mock JwtService jwtService;
    @Mock RefreshTokenService refreshTokenService;
    @Mock AppleSignInService appleSignInService;

    private AuthenticationService service;

    @BeforeEach
    void setUp() {
        service = new AuthenticationService(
                userRepository,
                authenticationManager,
                new BCryptPasswordEncoder(),
                mailService,
                socialTokenVerifier,
                jwtService,
                refreshTokenService,
                new AuthAppProperties(),
                appleSignInService
        );
    }

    @Test
    void returningUserGetsSessionWithoutUsernamePrompt() {
        SocialTokenVerifier.VerifiedIdentity identity =
                new SocialTokenVerifier.VerifiedIdentity("GOOGLE", "sub-1", "a@b.com", "Ada", null);
        when(socialTokenVerifier.verify("GOOGLE", "id-token", "nonce")).thenReturn(identity);

        UserEntity existing = new UserEntity();
        existing.setId(9L);
        existing.setUsername("ada");
        existing.setEmail("a@b.com");
        existing.setFullName("Ada");
        existing.setRole("USER");
        existing.setStatus(true);
        existing.setAuthProvider("GOOGLE");
        existing.setProviderSubject("sub-1");
        when(userRepository.findByAuthProviderAndProviderSubject("GOOGLE", "sub-1"))
                .thenReturn(Optional.of(existing));
        stubSessionTokens(existing);

        SocialLoginRequest request = new SocialLoginRequest();
        request.setProvider("GOOGLE");
        request.setIdToken("id-token");
        request.setNonce("nonce");

        LoginResponse response = service.socialLogin(request);
        assertEquals("ada", response.getUsername());
        assertNotNull(response.getToken());
        assertNotNull(response.getRefreshToken());
        assertFalse(response.isNeedsUsername());
    }

    @Test
    void firstLoginAsksForUsernameAndDoesNotCreateUserYet() {
        SocialTokenVerifier.VerifiedIdentity identity =
                new SocialTokenVerifier.VerifiedIdentity("APPLE", "sub-apple", "hide@privaterelay.appleid.com", null, null);
        when(socialTokenVerifier.verify(eq("APPLE"), eq("id-token"), eq("n1"))).thenReturn(identity);
        when(userRepository.findByAuthProviderAndProviderSubject("APPLE", "sub-apple"))
                .thenReturn(Optional.empty());
        when(userRepository.existsByEmail("hide@privaterelay.appleid.com")).thenReturn(false);
        when(jwtService.generateSocialRegistrationToken(any())).thenReturn("reg-token");

        SocialLoginRequest request = new SocialLoginRequest();
        request.setProvider("APPLE");
        request.setIdToken("id-token");
        request.setNonce("n1");
        request.setFullName("Ada Lovelace");
        request.setAuthorizationCode("auth-code");

        LoginResponse response = service.socialLogin(request);
        assertTrue(response.isNeedsUsername());
        assertEquals("reg-token", response.getRegistrationToken());
        assertEquals("Ada Lovelace", response.getSuggestedName());
        verify(userRepository, never()).save(any());
    }

    @Test
    void emailCollisionDoesNotAutoLinkAccounts() {
        SocialTokenVerifier.VerifiedIdentity identity =
                new SocialTokenVerifier.VerifiedIdentity("GOOGLE", "sub-new", "taken@example.com", "Neo", null);
        when(socialTokenVerifier.verify("GOOGLE", "id-token", null)).thenReturn(identity);
        when(userRepository.findByAuthProviderAndProviderSubject("GOOGLE", "sub-new"))
                .thenReturn(Optional.empty());
        when(userRepository.existsByEmail("taken@example.com")).thenReturn(true);

        SocialLoginRequest request = new SocialLoginRequest();
        request.setProvider("GOOGLE");
        request.setIdToken("id-token");

        SignupConflictException ex = assertThrows(SignupConflictException.class, () -> service.socialLogin(request));
        assertEquals("EMAIL_ALREADY_REGISTERED", ex.getCode());
        verify(userRepository, never()).save(any());
    }

    @Test
    void completingUsernameCreatesUserAndSession() {
        when(jwtService.parseTokenClaims("reg")).thenReturn(
                io.jsonwebtoken.Jwts.claims()
                        .subject("social-registration")
                        .add("typ", "social-registration")
                        .add("provider", "GOOGLE")
                        .add("subject", "sub-2")
                        .add("email", "new@example.com")
                        .add("fullName", "New User")
                        .build()
        );
        when(userRepository.findByAuthProviderAndProviderSubject("GOOGLE", "sub-2"))
                .thenReturn(Optional.empty());
        when(userRepository.existsByUsername("newuser")).thenReturn(false);
        when(userRepository.existsByEmail("new@example.com")).thenReturn(false);
        when(userRepository.save(any(UserEntity.class))).thenAnswer(inv -> {
            UserEntity user = inv.getArgument(0);
            user.setId(42L);
            return user;
        });
        when(jwtService.generateToken(any())).thenReturn("access");
        when(jwtService.getExpirationTime()).thenReturn(900_000L);
        when(refreshTokenService.issue(any())).thenAnswer(inv -> {
            UserEntity user = inv.getArgument(0);
            RefreshTokenEntity entity = RefreshTokenEntity.builder()
                    .id(UUID.randomUUID())
                    .userId(user.getId())
                    .tokenHash("hash")
                    .familyId(UUID.randomUUID())
                    .createdAt(java.time.Instant.now())
                    .expiresAt(java.time.Instant.now().plusSeconds(3600))
                    .build();
            return new RefreshTokenService.IssuedRefreshToken("refresh-raw", 3_600_000L, entity);
        });

        SocialLoginRequest request = new SocialLoginRequest();
        request.setProvider("GOOGLE");
        request.setRegistrationToken("reg");
        request.setUsername("newuser");

        LoginResponse response = service.socialLogin(request);
        assertEquals("newuser", response.getUsername());
        assertEquals("access", response.getToken());
        assertEquals("refresh-raw", response.getRefreshToken());
        verify(userRepository).save(any(UserEntity.class));
    }

    private void stubSessionTokens(UserEntity user) {
        when(jwtService.generateToken(user)).thenReturn("access-token");
        when(jwtService.getExpirationTime()).thenReturn(900_000L);
        RefreshTokenEntity entity = RefreshTokenEntity.builder()
                .id(UUID.randomUUID())
                .userId(user.getId())
                .tokenHash("h")
                .familyId(UUID.randomUUID())
                .createdAt(java.time.Instant.now())
                .expiresAt(java.time.Instant.now().plusSeconds(3600))
                .build();
        when(refreshTokenService.issue(user))
                .thenReturn(new RefreshTokenService.IssuedRefreshToken("refresh-token", 3_600_000L, entity));
    }
}
