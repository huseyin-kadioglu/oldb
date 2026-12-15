package org.hk.flixly.service;

import org.hk.flixly.model.DeleteAccountRequest;
import org.hk.flixly.model.UserEntity;
import org.hk.flixly.repository.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AccountDeletionServiceTest {

    @Mock UserRepository userRepository;
    @Mock SocialTokenVerifier socialTokenVerifier;
    @Mock AppleSignInService appleSignInService;
    @Mock AvatarStorageService avatarStorageService;
    @Mock RefreshTokenRepository refreshTokenRepository;
    @Mock PasswordResetTokenRepository passwordResetTokenRepository;
    @Mock AppleAuthCredentialRepository appleAuthCredentialRepository;
    @Mock PendingAppleRevokeRepository pendingAppleRevokeRepository;
    @Mock CommentRepository commentRepository;
    @Mock CommentLikeRepository commentLikeRepository;
    @Mock ActivityRepository activityRepository;
    @Mock UserBookMapRepository userBookMapRepository;
    @Mock AuthorRatingRepository authorRatingRepository;
    @Mock UserFollowRepository userFollowRepository;
    @Mock NotificationRepository notificationRepository;
    @Mock UserBadgeEntityRepository userBadgeEntityRepository;
    @Mock UserDailyReadCheckinRepository userDailyReadCheckinRepository;
    @Mock UserLoginDayRepository userLoginDayRepository;
    @Mock ProfileFeaturedBookRepository profileFeaturedBookRepository;
    @Mock ProfileShowcaseRepository profileShowcaseRepository;
    @Mock ProfileShowcaseBookRepository profileShowcaseBookRepository;
    @Mock UserBlockRepository userBlockRepository;
    @Mock ContentReportRepository contentReportRepository;

    private final BCryptPasswordEncoder encoder = new BCryptPasswordEncoder();
    private AccountDeletionService service;

    @BeforeEach
    void setUp() {
        service = new AccountDeletionService(
                userRepository,
                encoder,
                socialTokenVerifier,
                appleSignInService,
                avatarStorageService,
                refreshTokenRepository,
                passwordResetTokenRepository,
                appleAuthCredentialRepository,
                pendingAppleRevokeRepository,
                commentRepository,
                commentLikeRepository,
                activityRepository,
                userBookMapRepository,
                authorRatingRepository,
                userFollowRepository,
                notificationRepository,
                userBadgeEntityRepository,
                userDailyReadCheckinRepository,
                userLoginDayRepository,
                profileFeaturedBookRepository,
                profileShowcaseRepository,
                profileShowcaseBookRepository,
                userBlockRepository,
                contentReportRepository
        );
    }

    @Test
    void emailUserDeletesOwnedDataOnly() {
        UserEntity user = emailUser(5L, "pass12345");
        when(userRepository.findByEmail("a@example.com")).thenReturn(Optional.of(user));
        when(commentRepository.findIdsByUserId(5L)).thenReturn(List.of(11L, 12L));
        when(profileShowcaseRepository.findByUserIdOrderByPositionAscIdAsc(5L)).thenReturn(List.of());

        DeleteAccountRequest request = new DeleteAccountRequest();
        request.setConfirmed(true);
        request.setPassword("pass12345");

        service.deleteAccount(user, request);

        verify(commentLikeRepository).deleteByCommentIdIn(List.of(11L, 12L));
        verify(commentLikeRepository).deleteByUserId(5L);
        verify(commentRepository).deleteByUserId(5L);
        verify(userBookMapRepository).deleteByUserId(5L);
        verify(activityRepository).deleteByUserId(5L);
        verify(userBlockRepository).deleteByBlockerId(5L);
        verify(userBlockRepository).deleteByBlockedId(5L);
        verify(contentReportRepository).deleteByReporterId(5L);
        verify(contentReportRepository).deleteByReportedUserId(5L);
        verify(refreshTokenRepository).deleteByUserId(5L);
        verify(userRepository).delete(user);
        verify(avatarStorageService).deleteStoredFiles(any(), any());
    }

    @Test
    void refusesWrongPassword() {
        UserEntity user = emailUser(5L, "pass12345");
        when(userRepository.findByEmail("a@example.com")).thenReturn(Optional.of(user));
        DeleteAccountRequest request = new DeleteAccountRequest();
        request.setConfirmed(true);
        request.setPassword("wrong");
        assertThrows(BadCredentialsException.class, () -> service.deleteAccount(user, request));
        verify(userRepository, never()).delete(any());
    }

    @Test
    void socialUserRequiresMatchingIdentityToken() {
        UserEntity user = socialUser(8L, "GOOGLE", "sub-8");
        when(userRepository.findByEmail("g@example.com")).thenReturn(Optional.of(user));
        when(socialTokenVerifier.verify("GOOGLE", "id-token", "n"))
                .thenReturn(new SocialTokenVerifier.VerifiedIdentity("GOOGLE", "sub-8", "g@example.com", "G", null));
        when(commentRepository.findIdsByUserId(8L)).thenReturn(List.of());
        when(profileShowcaseRepository.findByUserIdOrderByPositionAscIdAsc(8L)).thenReturn(List.of());

        DeleteAccountRequest request = new DeleteAccountRequest();
        request.setConfirmed(true);
        request.setIdToken("id-token");
        request.setNonce("n");

        service.deleteAccount(user, request);
        verify(userRepository).delete(user);
        verify(socialTokenVerifier).verify("GOOGLE", "id-token", "n");
        verify(appleSignInService, never()).revokeStoredCredentialDetailed(anyLong());
    }

    @Test
    void socialUserCannotUsePasswordInsteadOfToken() {
        UserEntity user = socialUser(8L, "APPLE", "sub-a");
        when(userRepository.findByEmail("g@example.com")).thenReturn(Optional.of(user));
        DeleteAccountRequest request = new DeleteAccountRequest();
        request.setConfirmed(true);
        request.setPassword("anything");
        assertThrows(IllegalArgumentException.class, () -> service.deleteAccount(user, request));
        verify(userRepository, never()).delete(any());
    }

    @Test
    void appleRevokeFailureStillDeletesAndQueuesRetry() {
        UserEntity user = socialUser(9L, "APPLE", "sub-apple");
        when(userRepository.findByEmail("g@example.com")).thenReturn(Optional.of(user));
        when(socialTokenVerifier.verify(eq("APPLE"), eq("tok"), eq("n")))
                .thenReturn(new SocialTokenVerifier.VerifiedIdentity("APPLE", "sub-apple", null, null, null));
        when(appleSignInService.revokeStoredCredentialDetailed(9L))
                .thenReturn(AppleSignInService.RevokeResult.FAILED);
        var cred = org.hk.flixly.model.entity.AppleAuthCredentialEntity.builder()
                .userId(9L)
                .providerSubject("sub-apple")
                .encryptedRefreshToken("enc")
                .createdAt(java.time.Instant.now())
                .updatedAt(java.time.Instant.now())
                .build();
        when(appleAuthCredentialRepository.findByUserId(9L)).thenReturn(Optional.of(cred));
        when(commentRepository.findIdsByUserId(9L)).thenReturn(List.of());
        when(profileShowcaseRepository.findByUserIdOrderByPositionAscIdAsc(9L)).thenReturn(List.of());

        DeleteAccountRequest request = new DeleteAccountRequest();
        request.setConfirmed(true);
        request.setIdToken("tok");
        request.setNonce("n");

        service.deleteAccount(user, request);
        verify(pendingAppleRevokeRepository).save(any());
        verify(userRepository).delete(user);
    }

    private UserEntity emailUser(Long id, String rawPassword) {
        UserEntity user = new UserEntity();
        user.setId(id);
        user.setEmail("a@example.com");
        user.setUsername("alice");
        user.setPassword(encoder.encode(rawPassword));
        user.setAuthProvider("EMAIL");
        user.setStatus(true);
        return user;
    }

    private UserEntity socialUser(Long id, String provider, String subject) {
        UserEntity user = new UserEntity();
        user.setId(id);
        user.setEmail("g@example.com");
        user.setUsername("social");
        user.setPassword(encoder.encode("random"));
        user.setAuthProvider(provider);
        user.setProviderSubject(subject);
        user.setStatus(true);
        return user;
    }
}
