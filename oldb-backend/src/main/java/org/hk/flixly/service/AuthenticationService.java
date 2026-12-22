package org.hk.flixly.service;

import io.jsonwebtoken.Claims;
import org.hk.flixly.config.AuthAppProperties;
import org.hk.flixly.exception.SignupConflictException;
import org.hk.flixly.model.LoginResponse;
import org.hk.flixly.model.LoginUserDto;
import org.hk.flixly.model.MailRequest;
import org.hk.flixly.model.RegisterUserDto;
import org.hk.flixly.model.SignupResponse;
import org.hk.flixly.model.SocialLoginRequest;
import org.hk.flixly.model.UserEntity;
import org.hk.flixly.repository.UserRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.DisabledException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

@Service
public class AuthenticationService {
    private static final Logger log = LoggerFactory.getLogger(AuthenticationService.class);

    public static final String GENERIC_ACTIVATION_RESEND_MESSAGE =
            "Eğer bu e-posta ile aktivasyon bekleyen bir hesap varsa, yeni bir bağlantı gönderildi.";

    private final UserRepository userRepository;
    private final BCryptPasswordEncoder passwordEncoder;
    private final AuthenticationManager authenticationManager;
    private final MailService mailService;
    private final SocialTokenVerifier socialTokenVerifier;
    private final JwtService jwtService;
    private final RefreshTokenService refreshTokenService;
    private final AuthAppProperties authAppProperties;
    private final AppleSignInService appleSignInService;

    public AuthenticationService(
            UserRepository userRepository,
            AuthenticationManager authenticationManager,
            BCryptPasswordEncoder passwordEncoder,
            MailService mailService,
            SocialTokenVerifier socialTokenVerifier,
            JwtService jwtService,
            RefreshTokenService refreshTokenService,
            AuthAppProperties authAppProperties,
            AppleSignInService appleSignInService
    ) {
        this.authenticationManager = authenticationManager;
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.mailService = mailService;
        this.socialTokenVerifier = socialTokenVerifier;
        this.jwtService = jwtService;
        this.refreshTokenService = refreshTokenService;
        this.authAppProperties = authAppProperties;
        this.appleSignInService = appleSignInService;
    }

    public SignupResponse signup(RegisterUserDto dto) {
        if (dto == null || dto.getEmail() == null || dto.getEmail().isBlank()) {
            throw new IllegalArgumentException("E-posta gerekli.");
        }
        if (dto.getPassword() == null || dto.getPassword().length() < 8) {
            throw new IllegalArgumentException("Şifre en az 8 karakter olmalı.");
        }
        String username = normalizeUsername(dto.getUsername());
        if (username == null) {
            throw new IllegalArgumentException("Kullanıcı adı 3–24 karakter olmalı ve yalnızca harf, rakam, alt çizgi içermelidir.");
        }
        dto.setUsername(username);
        dto.setEmail(dto.getEmail().trim());

        Optional<UserEntity> existingByEmail = userRepository.findByEmail(dto.getEmail());
        if (existingByEmail.isPresent()) {
            UserEntity existing = existingByEmail.get();
            if (existing.isStatus()) {
                throw new SignupConflictException(
                        "EMAIL_ALREADY_ACTIVE",
                        "Bu e-posta zaten kayıtlı. Giriş yapabilirsiniz."
                );
            }
            // Pending (unactivated) account: never overwrite the stored password or name.
            // Otherwise anyone could register a victim's e-mail with their own password and the
            // victim's activation click would hand over the account. Only re-send the activation mail.
            boolean sent = trySendActivationEmail(existing);
            return SignupResponse.activationResent(sent);
        }

        Optional<UserEntity> existingByUsername = userRepository.findByUsername(dto.getUsername());
        if (existingByUsername.isPresent()) {
            UserEntity existing = existingByUsername.get();
            if (existing.isStatus()) {
                throw new SignupConflictException(
                        "USERNAME_TAKEN",
                        "Bu kullanıcı adı zaten kullanılıyor."
                );
            }
            throw new SignupConflictException(
                    "USERNAME_TAKEN",
                    "Bu kullanıcı adı zaten kullanılıyor."
            );
        }

        UserEntity user = new UserEntity();
        user.setUsername(dto.getUsername());
        user.setEmail(dto.getEmail());
        user.setRole("USER");
        user.setPassword(passwordEncoder.encode(dto.getPassword()));
        user.setFullName(dto.getFullName());
        user.setStatus(false);
        user.setActivationToken(UUID.randomUUID().toString());
        user.setTokenExpiry(LocalDateTime.now().plusHours(24));

        userRepository.save(user);
        boolean sent = trySendActivationEmail(user);

        return SignupResponse.created(sent);
    }

    @Transactional
    public String resendActivation(String email) {
        if (email == null || email.isBlank()) {
            return GENERIC_ACTIVATION_RESEND_MESSAGE;
        }
        Optional<UserEntity> found = userRepository.findByEmail(email.trim());
        if (found.isEmpty()) {
            return GENERIC_ACTIVATION_RESEND_MESSAGE;
        }
        UserEntity user = found.get();
        if (user.isStatus()) {
            return GENERIC_ACTIVATION_RESEND_MESSAGE;
        }
        if (!mailService.isConfigured()) {
            return "Aktivasyon e-postası gönderilemedi: SMTP yapılandırılmamış.";
        }
        try {
            sendActivationEmail(user);
            return GENERIC_ACTIVATION_RESEND_MESSAGE;
        } catch (RuntimeException ex) {
            log.warn("Aktivasyon yeniden gönderilemedi: {}", user.getEmail(), ex);
            return "Aktivasyon e-postası gönderilemedi. Lütfen daha sonra tekrar deneyin.";
        }
    }

    /** @return true if mail was sent */
    private boolean trySendActivationEmail(UserEntity user) {
        try {
            sendActivationEmail(user);
            return true;
        } catch (RuntimeException ex) {
            log.warn("Aktivasyon maili gönderilemedi: {}", user.getEmail(), ex);
            return false;
        }
    }

    private void sendActivationEmail(UserEntity user) {
        if (!mailService.isConfigured()) {
            throw new IllegalStateException("SMTP yapılandırılmamış");
        }
        user.setActivationToken(UUID.randomUUID().toString());
        user.setTokenExpiry(LocalDateTime.now().plusHours(24));
        userRepository.save(user);

        String encodedToken = URLEncoder.encode(user.getActivationToken(), StandardCharsets.UTF_8);
        String base = authAppProperties.getActivationBaseUrl();
        if (base == null || base.isBlank()) {
            base = "http://localhost:8080/api/auth/activate";
        }
        String separator = base.contains("?") ? "&" : "?";
        String activationLink = base + separator + "token=" + encodedToken;
        String mailBody = buildActivationEmail(user.getFullName(), activationLink);

        MailRequest emailRequest = new MailRequest();
        emailRequest.setTo(user.getEmail());
        emailRequest.setSubject("Hesap Aktivasyonu");
        emailRequest.setBody(mailBody);

        mailService.sendHtmlEmail(emailRequest);
    }

    private String buildActivationEmail(String fullName, String link) {

        // XSS veya HTML bozulmasını engelle
        String safeName = (fullName == null || fullName.isBlank() ? "" : fullName)
                .replace("&", "&amp;")
                .replace("<", "&lt;")
                .replace(">", "&gt;");

        return new StringBuilder()
                .append("<div style='font-family:Graphik-Light-Web, sans-serif; ")
                .append("background-color:#1e242b; padding:40px; color:#ffffff;'>")

                .append("<div style='background:#2a2f38; padding:30px; border-radius:12px; max-width:600px; margin:auto;'>")

                .append("<h2 style='color:#fbc401; font-weight:400;'>Merhaba ")
                .append(safeName)
                .append(",</h2>")

                .append("<p style='color:#aaa; font-size:1.1rem;'>")
                .append("Hesabınızı aktifleştirmek için aşağıdaki butona tıklayın:")
                .append("</p>")

                .append("<div style='text-align:center; margin:30px 0;'>")
                .append("<a href='")
                .append(link)
                .append("' style='background:#fbc401; color:#000; padding:12px 20px; text-decoration:none; ")
                .append("border-radius:8px; font-size:1rem;'>Hesabı Aktifleştir</a>")
                .append("</div>")

                .append("<p style='color:#aaa;'>Bu link 24 saat geçerlidir. Eğer süresi dolarsa yeni aktivasyon talebi oluşturabilirsiniz.</p>")
                .append("<p style='color:#aaa;'>Herhangi bir sorun yaşarsanız bizimle iletişime geçebilirsiniz.</p>")

                .append("<p style='margin-top:30px; color:#888;'>Saygılarımızla,<br/>OLDB Ekibi</p>")

                .append("</div>")
                .append("</div>")
                .toString();
    }

    public boolean activateUser(String token) {
        Optional<UserEntity> optionalUser = userRepository.findByActivationToken(token);
        if (optionalUser.isPresent()) {
            UserEntity user = optionalUser.get();
            if (user.getTokenExpiry().isBefore(LocalDateTime.now())) {
                return false; // Süresi dolmuş token
            }
            user.setStatus(true);
            user.setActivationToken(null);
            user.setTokenExpiry(null);
            userRepository.save(user);
            return true;
        }
        return false;
    }

    public UserEntity authenticate(LoginUserDto input) {
        try {
            authenticationManager.authenticate(
                    new UsernamePasswordAuthenticationToken(input.getEmail(), input.getPassword()));
        } catch (BadCredentialsException ex) {
            throw new BadCredentialsException("E-posta veya şifre hatalı.");
        }

        return userRepository.findByEmailAndStatus(input.getEmail(), true)
                .orElseThrow(() -> new DisabledException("Hesabınız henüz aktifleştirilmemiş. Lütfen e-postanızı kontrol edin."));
    }

    @Transactional
    public LoginResponse login(LoginUserDto input) {
        return toLoginResponse(authenticate(input));
    }

    @Transactional
    public LoginResponse refresh(String rawRefreshToken) {
        RefreshTokenService.RotatedSession rotated = refreshTokenService.rotate(rawRefreshToken);
        return toLoginResponse(rotated.user(), rotated.refresh());
    }

    @Transactional
    public LoginResponse socialLogin(SocialLoginRequest request) {
        if (request.getRegistrationToken() != null && !request.getRegistrationToken().isBlank()) {
            return completeSocialRegistration(request);
        }

        SocialTokenVerifier.VerifiedIdentity verified =
                socialTokenVerifier.verify(request.getProvider(), request.getIdToken(), request.getNonce());
        SocialTokenVerifier.VerifiedIdentity identity = withClientFullName(verified, request.getFullName());

        Optional<UserEntity> byProvider = userRepository.findByAuthProviderAndProviderSubject(
                identity.provider(), identity.subject());
        if (byProvider.isPresent()) {
            UserEntity existing = byProvider.get();
            enrichReturningSocialUser(existing, identity);
            userRepository.save(existing);
            LoginResponse response = toLoginResponse(existing);
            maybeStoreAppleCredential(existing, identity, request.getAuthorizationCode());
            return response;
        }

        // Do NOT auto-link by email alone — ownership is provider subject only.
        if (identity.email() != null && !identity.email().isBlank()
                && !identity.email().endsWith("@users.oldb.local")
                && userRepository.existsByEmail(identity.email())) {
            throw new SignupConflictException(
                    "EMAIL_ALREADY_REGISTERED",
                    "Bu e-posta ile kayıtlı bir hesap var. E-posta ve şifre ile giriş yapın; hesaplar otomatik birleştirilmez."
            );
        }

        String username = normalizeUsername(request.getUsername());
        if (username == null) {
            LoginResponse pending = new LoginResponse();
            pending.setNeedsUsername(true);
            pending.setSuggestedName(suggestDisplayName(identity));
            pending.setEmail(identity.email());
            pending.setRegistrationToken(issueRegistrationToken(identity, request.getAuthorizationCode()));
            return pending;
        }
        return createSocialUser(identity, username, request.getAuthorizationCode());
    }

    private LoginResponse completeSocialRegistration(SocialLoginRequest request) {
        Claims claims = jwtService.parseTokenClaims(request.getRegistrationToken());
        if (!"social-registration".equals(claims.getSubject())
                || !"social-registration".equals(String.valueOf(claims.get("typ")))) {
            throw new IllegalArgumentException("Kayıt oturumu geçersiz veya süresi dolmuş.");
        }
        SocialTokenVerifier.VerifiedIdentity identity = new SocialTokenVerifier.VerifiedIdentity(
                String.valueOf(claims.get("provider")),
                String.valueOf(claims.get("subject")),
                nullSafeClaim(claims, "email"),
                nullSafeClaim(claims, "fullName"),
                nullSafeClaim(claims, "avatarUrl")
        );
        String authorizationCode = nullSafeClaim(claims, "authorizationCode");
        String username = normalizeUsername(request.getUsername());
        if (username == null) {
            throw new IllegalArgumentException("Kullanıcı adı gerekli.");
        }
        Optional<UserEntity> existing = userRepository.findByAuthProviderAndProviderSubject(
                identity.provider(), identity.subject());
        if (existing.isPresent()) {
            return toLoginResponse(existing.get());
        }
        if (identity.email() != null && !identity.email().isBlank()
                && !identity.email().endsWith("@users.oldb.local")
                && userRepository.existsByEmail(identity.email())) {
            throw new SignupConflictException(
                    "EMAIL_ALREADY_REGISTERED",
                    "Bu e-posta ile kayıtlı bir hesap var. E-posta ve şifre ile giriş yapın; hesaplar otomatik birleştirilmez."
            );
        }
        return createSocialUser(identity, username, authorizationCode);
    }

    private LoginResponse createSocialUser(
            SocialTokenVerifier.VerifiedIdentity identity,
            String username,
            String authorizationCode
    ) {
        if (userRepository.existsByUsername(username)) {
            throw new SignupConflictException("USERNAME_TAKEN", "Bu kullanıcı adı zaten kullanılıyor.");
        }
        String email = identity.email();
        if (email == null || email.isBlank()) {
            // Apple Hide My Email may omit email after the first grant; use a stable synthetic mailbox.
            email = identity.provider().toLowerCase(Locale.ROOT) + "." + identity.subject() + "@users.oldb.local";
        }
        if (userRepository.existsByEmail(email)) {
            throw new SignupConflictException(
                    "EMAIL_ALREADY_REGISTERED",
                    "Bu e-posta ile kayıtlı bir hesap var. E-posta ve şifre ile giriş yapın; hesaplar otomatik birleştirilmez."
            );
        }

        UserEntity user = new UserEntity();
        user.setUsername(username);
        user.setEmail(email);
        String displayName = suggestDisplayName(identity);
        user.setFullName(displayName != null ? displayName : username);
        user.setRole("USER");
        user.setPassword(passwordEncoder.encode(UUID.randomUUID().toString()));
        user.setStatus(true);
        user.setAuthProvider(identity.provider());
        user.setProviderSubject(identity.subject());
        user.setAvatarUrl(identity.avatarUrl());
        userRepository.save(user);
        maybeStoreAppleCredential(user, identity, authorizationCode);
        return toLoginResponse(user);
    }

    private void enrichReturningSocialUser(UserEntity user, SocialTokenVerifier.VerifiedIdentity identity) {
        // Subsequent Apple logins often omit the name — never wipe an existing full name.
        if ((user.getFullName() == null || user.getFullName().isBlank())
                && identity.fullName() != null && !identity.fullName().isBlank()) {
            user.setFullName(identity.fullName());
        }
        if (user.getAvatarUrl() == null && identity.avatarUrl() != null) {
            user.setAvatarUrl(identity.avatarUrl());
        }
        if ((user.getEmail() == null || user.getEmail().endsWith("@users.oldb.local"))
                && identity.email() != null && !identity.email().isBlank()
                && !userRepository.existsByEmail(identity.email())) {
            user.setEmail(identity.email());
        }
    }

    private void maybeStoreAppleCredential(
            UserEntity user,
            SocialTokenVerifier.VerifiedIdentity identity,
            String authorizationCode
    ) {
        if (!"APPLE".equals(identity.provider())) {
            return;
        }
        appleSignInService.exchangeAndStore(user.getId(), identity.subject(), authorizationCode);
    }

    private String issueRegistrationToken(SocialTokenVerifier.VerifiedIdentity identity, String authorizationCode) {
        Map<String, Object> claims = new HashMap<>();
        claims.put("typ", "social-registration");
        claims.put("provider", identity.provider());
        claims.put("subject", identity.subject());
        claims.put("email", identity.email());
        claims.put("fullName", identity.fullName());
        claims.put("avatarUrl", identity.avatarUrl());
        if (authorizationCode != null && !authorizationCode.isBlank()) {
            claims.put("authorizationCode", authorizationCode);
        }
        return jwtService.generateSocialRegistrationToken(claims);
    }

    private static SocialTokenVerifier.VerifiedIdentity withClientFullName(
            SocialTokenVerifier.VerifiedIdentity identity,
            String clientFullName
    ) {
        if (clientFullName == null || clientFullName.isBlank()) {
            return identity;
        }
        if (identity.fullName() != null && !identity.fullName().isBlank()) {
            return identity;
        }
        return new SocialTokenVerifier.VerifiedIdentity(
                identity.provider(),
                identity.subject(),
                identity.email(),
                clientFullName.trim(),
                identity.avatarUrl()
        );
    }

    private static String suggestDisplayName(SocialTokenVerifier.VerifiedIdentity identity) {
        if (identity.fullName() != null && !identity.fullName().isBlank()) {
            return identity.fullName().trim();
        }
        if (identity.email() != null && identity.email().contains("@")
                && !identity.email().endsWith("@users.oldb.local")) {
            return identity.email().substring(0, identity.email().indexOf('@'));
        }
        return null;
    }

    private static String nullSafeClaim(Claims claims, String name) {
        Object value = claims.get(name);
        if (value == null) return null;
        String text = String.valueOf(value);
        return text.isBlank() || "null".equals(text) ? null : text;
    }

    private LoginResponse toLoginResponse(UserEntity user) {
        RefreshTokenService.IssuedRefreshToken refresh = refreshTokenService.issue(user);
        return toLoginResponse(user, refresh);
    }

    private LoginResponse toLoginResponse(UserEntity user, RefreshTokenService.IssuedRefreshToken refresh) {
        LoginResponse response = new LoginResponse();
        response.setToken(jwtService.generateToken(user));
        response.setExpiresIn(jwtService.getExpirationTime());
        response.setRefreshToken(refresh.rawToken());
        response.setRefreshExpiresIn(refresh.expiresInMs());
        response.setUsername(user.getProfilName());
        response.setProfileName(user.getProfilName());
        response.setRole(user.getRole());
        String provider = user.getAuthProvider();
        response.setAuthProvider(provider == null || provider.isBlank() ? "EMAIL" : provider.trim().toUpperCase(Locale.ROOT));
        response.setAvatarUrl(user.getAvatarUrl());
        response.setContributionPoint(user.getContributionPoint());
        response.setNeedsUsername(false);
        response.setEmail(user.getEmail());
        return response;
    }

    private static String normalizeUsername(String raw) {
        if (raw == null) return null;
        String username = raw.trim().toLowerCase(Locale.ROOT);
        if (username.isEmpty()) return null;
        if (!username.matches("^[a-z0-9_]{3,24}$")) {
            throw new IllegalArgumentException("Kullanıcı adı 3–24 karakter olmalı ve yalnızca harf, rakam, alt çizgi içermelidir.");
        }
        return username;
    }
}