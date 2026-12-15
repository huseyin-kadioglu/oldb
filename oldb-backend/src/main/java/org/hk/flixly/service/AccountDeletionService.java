package org.hk.flixly.service;

import org.hk.flixly.model.DeleteAccountRequest;
import org.hk.flixly.model.UserEntity;
import org.hk.flixly.model.entity.AppleAuthCredentialEntity;
import org.hk.flixly.model.entity.PendingAppleRevokeEntity;
import org.hk.flixly.model.entity.ProfileShowcaseEntity;
import org.hk.flixly.repository.*;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.Locale;

@Service
public class AccountDeletionService {

    private static final Logger log = LoggerFactory.getLogger(AccountDeletionService.class);

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final SocialTokenVerifier socialTokenVerifier;
    private final AppleSignInService appleSignInService;
    private final AvatarStorageService avatarStorageService;
    private final RefreshTokenRepository refreshTokenRepository;
    private final PasswordResetTokenRepository passwordResetTokenRepository;
    private final AppleAuthCredentialRepository appleAuthCredentialRepository;
    private final PendingAppleRevokeRepository pendingAppleRevokeRepository;
    private final CommentRepository commentRepository;
    private final CommentLikeRepository commentLikeRepository;
    private final ActivityRepository activityRepository;
    private final UserBookMapRepository userBookMapRepository;
    private final AuthorRatingRepository authorRatingRepository;
    private final UserFollowRepository userFollowRepository;
    private final NotificationRepository notificationRepository;
    private final UserBadgeEntityRepository userBadgeEntityRepository;
    private final UserDailyReadCheckinRepository userDailyReadCheckinRepository;
    private final UserLoginDayRepository userLoginDayRepository;
    private final ProfileFeaturedBookRepository profileFeaturedBookRepository;
    private final ProfileShowcaseRepository profileShowcaseRepository;
    private final ProfileShowcaseBookRepository profileShowcaseBookRepository;
    private final UserBlockRepository userBlockRepository;
    private final ContentReportRepository contentReportRepository;

    public AccountDeletionService(
            UserRepository userRepository,
            PasswordEncoder passwordEncoder,
            SocialTokenVerifier socialTokenVerifier,
            AppleSignInService appleSignInService,
            AvatarStorageService avatarStorageService,
            RefreshTokenRepository refreshTokenRepository,
            PasswordResetTokenRepository passwordResetTokenRepository,
            AppleAuthCredentialRepository appleAuthCredentialRepository,
            PendingAppleRevokeRepository pendingAppleRevokeRepository,
            CommentRepository commentRepository,
            CommentLikeRepository commentLikeRepository,
            ActivityRepository activityRepository,
            UserBookMapRepository userBookMapRepository,
            AuthorRatingRepository authorRatingRepository,
            UserFollowRepository userFollowRepository,
            NotificationRepository notificationRepository,
            UserBadgeEntityRepository userBadgeEntityRepository,
            UserDailyReadCheckinRepository userDailyReadCheckinRepository,
            UserLoginDayRepository userLoginDayRepository,
            ProfileFeaturedBookRepository profileFeaturedBookRepository,
            ProfileShowcaseRepository profileShowcaseRepository,
            ProfileShowcaseBookRepository profileShowcaseBookRepository,
            UserBlockRepository userBlockRepository,
            ContentReportRepository contentReportRepository
    ) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.socialTokenVerifier = socialTokenVerifier;
        this.appleSignInService = appleSignInService;
        this.avatarStorageService = avatarStorageService;
        this.refreshTokenRepository = refreshTokenRepository;
        this.passwordResetTokenRepository = passwordResetTokenRepository;
        this.appleAuthCredentialRepository = appleAuthCredentialRepository;
        this.pendingAppleRevokeRepository = pendingAppleRevokeRepository;
        this.commentRepository = commentRepository;
        this.commentLikeRepository = commentLikeRepository;
        this.activityRepository = activityRepository;
        this.userBookMapRepository = userBookMapRepository;
        this.authorRatingRepository = authorRatingRepository;
        this.userFollowRepository = userFollowRepository;
        this.notificationRepository = notificationRepository;
        this.userBadgeEntityRepository = userBadgeEntityRepository;
        this.userDailyReadCheckinRepository = userDailyReadCheckinRepository;
        this.userLoginDayRepository = userLoginDayRepository;
        this.profileFeaturedBookRepository = profileFeaturedBookRepository;
        this.profileShowcaseRepository = profileShowcaseRepository;
        this.profileShowcaseBookRepository = profileShowcaseBookRepository;
        this.userBlockRepository = userBlockRepository;
        this.contentReportRepository = contentReportRepository;
    }

    @Transactional
    public void deleteAccount(UserDetails principal, DeleteAccountRequest request) {
        if (request == null || !request.isConfirmed()) {
            throw new IllegalArgumentException("Hesap silme için onay gerekli.");
        }
        UserEntity user = userRepository.findByEmail(principal.getUsername())
                .orElseThrow(() -> new BadCredentialsException("Oturum geçersiz."));

        reauthenticate(user, request);

        Long userId = user.getId();
        String avatarUrl = user.getAvatarUrl();
        String pendingAvatar = user.getPendingAvatarUrl();

        // Best-effort Apple revoke — never blocks local deletion.
        queueOrRevokeApple(user, request);

        // Owned content (never books/authors catalog)
        List<Long> commentIds = commentRepository.findIdsByUserId(userId);
        if (!commentIds.isEmpty()) {
            commentLikeRepository.deleteByCommentIdIn(commentIds);
        }
        commentLikeRepository.deleteByUserId(userId);
        commentRepository.deleteByUserId(userId);

        List<ProfileShowcaseEntity> showcases = profileShowcaseRepository.findByUserIdOrderByPositionAscIdAsc(userId);
        if (!showcases.isEmpty()) {
            List<Long> showcaseIds = showcases.stream().map(ProfileShowcaseEntity::getId).toList();
            profileShowcaseBookRepository.deleteByShowcaseIdIn(showcaseIds);
        }
        profileShowcaseRepository.deleteByUserId(userId);
        profileFeaturedBookRepository.deleteByUserId(userId);

        activityRepository.deleteByUserId(userId);
        userBookMapRepository.deleteByUserId(userId);
        authorRatingRepository.deleteByUserId(userId);
        userFollowRepository.deleteByFollowerId(userId);
        userFollowRepository.deleteByFollowingId(userId);
        userBlockRepository.deleteByBlockerId(userId);
        userBlockRepository.deleteByBlockedId(userId);
        contentReportRepository.deleteByReporterId(userId);
        contentReportRepository.deleteByReportedUserId(userId);
        notificationRepository.deleteByUserId(userId);
        notificationRepository.deleteByActorId(userId);
        userBadgeEntityRepository.deleteByUserId(userId);
        userDailyReadCheckinRepository.deleteByUserId(userId);
        userLoginDayRepository.deleteByUserId(userId);

        refreshTokenRepository.deleteByUserId(userId);
        passwordResetTokenRepository.deleteByUserId(userId);
        appleAuthCredentialRepository.deleteByUserId(userId);

        userRepository.delete(user);

        avatarStorageService.deleteStoredFiles(avatarUrl, pendingAvatar);
        log.info("Account deleted for userId={}", userId);
    }

    private void reauthenticate(UserEntity user, DeleteAccountRequest request) {
        String provider = normalizeProvider(user.getAuthProvider());
        if ("GOOGLE".equals(provider) || "APPLE".equals(provider)) {
            if (request.getIdToken() == null || request.getIdToken().isBlank()) {
                throw new IllegalArgumentException("Sosyal hesap silmek için yeniden giriş jetonu gerekli.");
            }
            SocialTokenVerifier.VerifiedIdentity identity = socialTokenVerifier.verify(
                    provider, request.getIdToken(), request.getNonce());
            if (!provider.equals(identity.provider())
                    || user.getProviderSubject() == null
                    || !user.getProviderSubject().equals(identity.subject())) {
                throw new BadCredentialsException("Kimlik doğrulama başarısız. Aynı hesapla yeniden giriş yapın.");
            }
            return;
        }
        if (request.getPassword() == null || request.getPassword().isBlank()) {
            throw new IllegalArgumentException("Hesap silmek için şifrenizi girin.");
        }
        if (!passwordEncoder.matches(request.getPassword(), user.getPassword())) {
            throw new BadCredentialsException("Şifre hatalı.");
        }
    }

    private void queueOrRevokeApple(UserEntity user, DeleteAccountRequest request) {
        if (!"APPLE".equals(normalizeProvider(user.getAuthProvider()))) {
            return;
        }
        if (request.getAuthorizationCode() != null && !request.getAuthorizationCode().isBlank()) {
            appleSignInService.exchangeAndStore(user.getId(), user.getProviderSubject(), request.getAuthorizationCode());
        }
        AppleSignInService.RevokeResult result = appleSignInService.revokeStoredCredentialDetailed(user.getId());
        if (result == AppleSignInService.RevokeResult.FAILED) {
            appleAuthCredentialRepository.findByUserId(user.getId()).ifPresent(cred ->
                    enqueuePendingRevoke(cred));
        }
    }

    private void enqueuePendingRevoke(AppleAuthCredentialEntity cred) {
        if (cred.getEncryptedRefreshToken() == null) {
            return;
        }
        PendingAppleRevokeEntity pending = PendingAppleRevokeEntity.builder()
                .providerSubject(cred.getProviderSubject())
                .encryptedRefreshToken(cred.getEncryptedRefreshToken())
                .createdAt(Instant.now())
                .attemptCount(1)
                .lastAttemptAt(Instant.now())
                .lastError("revoke_failed_during_account_deletion")
                .build();
        pendingAppleRevokeRepository.save(pending);
        log.warn("Apple revoke queued for later retry, subject={}", cred.getProviderSubject());
    }

    private static String normalizeProvider(String raw) {
        if (raw == null || raw.isBlank()) {
            return "EMAIL";
        }
        return raw.trim().toUpperCase(Locale.ROOT);
    }
}
