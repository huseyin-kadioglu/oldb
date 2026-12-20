package org.hk.flixly.service;

import org.hk.flixly.config.AuthAppProperties;
import org.hk.flixly.model.MailRequest;
import org.hk.flixly.model.UserEntity;
import org.hk.flixly.model.entity.PasswordResetTokenEntity;
import org.hk.flixly.repository.PasswordResetTokenRepository;
import org.hk.flixly.repository.UserRepository;
import org.hk.flixly.security.TokenHasher;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.Optional;

@Service
public class PasswordResetService {

    private static final Logger log = LoggerFactory.getLogger(PasswordResetService.class);
    private static final long RESET_TTL_MS = 3_600_000L; // 1 hour

    /** Generic response — never reveal whether the email exists. */
    public static final String GENERIC_FORGOT_MESSAGE =
            "Eğer bu e-posta sistemde kayıtlıysa, şifre sıfırlama bağlantısı gönderildi.";
    public static final String SMTP_MISSING_MESSAGE =
            "E-posta gönderilemedi: SMTP yapılandırılmamış.";
    public static final String SEND_FAILED_MESSAGE =
            "Şifre sıfırlama e-postası gönderilemedi. Lütfen daha sonra tekrar deneyin.";

    private final UserRepository userRepository;
    private final PasswordResetTokenRepository passwordResetTokenRepository;
    private final RefreshTokenService refreshTokenService;
    private final MailService mailService;
    private final AuthAppProperties authAppProperties;
    private final BCryptPasswordEncoder passwordEncoder;

    public PasswordResetService(
            UserRepository userRepository,
            PasswordResetTokenRepository passwordResetTokenRepository,
            RefreshTokenService refreshTokenService,
            MailService mailService,
            AuthAppProperties authAppProperties,
            BCryptPasswordEncoder passwordEncoder
    ) {
        this.userRepository = userRepository;
        this.passwordResetTokenRepository = passwordResetTokenRepository;
        this.refreshTokenService = refreshTokenService;
        this.mailService = mailService;
        this.authAppProperties = authAppProperties;
        this.passwordEncoder = passwordEncoder;
    }

    @Transactional
    public String requestReset(String email) {
        if (!mailService.isConfigured()) {
            throw new IllegalStateException(SMTP_MISSING_MESSAGE);
        }
        if (email == null || email.isBlank()) {
            return GENERIC_FORGOT_MESSAGE;
        }
        Optional<UserEntity> found = userRepository.findByEmail(email.trim());
        if (found.isEmpty() || !found.get().isStatus()) {
            return GENERIC_FORGOT_MESSAGE;
        }
        UserEntity user = found.get();
        Instant now = Instant.now();
        passwordResetTokenRepository.invalidateUnusedForUser(user.getId(), now);

        String raw = TokenHasher.newOpaqueToken();
        PasswordResetTokenEntity entity = PasswordResetTokenEntity.builder()
                .userId(user.getId())
                .tokenHash(TokenHasher.sha256Hex(raw))
                .createdAt(now)
                .expiresAt(now.plusMillis(RESET_TTL_MS))
                .build();
        passwordResetTokenRepository.save(entity);

        String link = buildResetLink(raw);
        MailRequest mail = new MailRequest();
        mail.setTo(user.getEmail());
        mail.setSubject("Şifre sıfırlama");
        mail.setBody(buildResetEmail(user.getFullName(), link));
        try {
            mailService.sendHtmlEmail(mail);
        } catch (RuntimeException ex) {
            log.warn("Şifre sıfırlama maili gönderilemedi: {}", user.getEmail(), ex);
            throw new IllegalStateException(SEND_FAILED_MESSAGE);
        }
        return GENERIC_FORGOT_MESSAGE;
    }

    @Transactional
    public void resetPassword(String rawToken, String newPassword) {
        if (rawToken == null || rawToken.isBlank()) {
            throw new IllegalArgumentException("Sıfırlama bağlantısı geçersiz veya süresi dolmuş.");
        }
        if (newPassword == null || newPassword.length() < 8) {
            throw new IllegalArgumentException("Yeni şifre en az 8 karakter olmalı.");
        }

        PasswordResetTokenEntity token = passwordResetTokenRepository
                .findByTokenHash(TokenHasher.sha256Hex(rawToken.trim()))
                .orElseThrow(() -> new IllegalArgumentException("Sıfırlama bağlantısı geçersiz veya süresi dolmuş."));

        Instant now = Instant.now();
        if (token.getUsedAt() != null || token.getExpiresAt().isBefore(now)) {
            throw new IllegalArgumentException("Sıfırlama bağlantısı geçersiz veya süresi dolmuş.");
        }

        UserEntity user = userRepository.findById(token.getUserId().intValue())
                .orElseThrow(() -> new IllegalArgumentException("Sıfırlama bağlantısı geçersiz veya süresi dolmuş."));

        user.setPassword(passwordEncoder.encode(newPassword));
        userRepository.save(user);

        token.setUsedAt(now);
        passwordResetTokenRepository.save(token);
        passwordResetTokenRepository.invalidateUnusedForUser(user.getId(), now);
        refreshTokenService.revokeAllForUser(user.getId());
    }

    private String buildResetLink(String rawToken) {
        String template = authAppProperties.getPasswordResetUrlTemplate();
        if (template == null || template.isBlank()) {
            template = "http://localhost:8081/reset-password?token={token}";
        }
        return template.replace("{token}", rawToken);
    }

    private String buildResetEmail(String fullName, String link) {
        String safeName = fullName == null ? "" : fullName.replace("<", "&lt;").replace(">", "&gt;");
        return new StringBuilder()
                .append("<div style='font-family:Graphik-Light-Web, sans-serif; background-color:#1e242b; padding:40px; color:#ffffff;'>")
                .append("<div style='background:#2a2f38; padding:30px; border-radius:12px; max-width:600px; margin:auto;'>")
                .append("<h2 style='color:#fbc401; font-weight:400;'>Merhaba ").append(safeName).append(",</h2>")
                .append("<p style='color:#aaa; font-size:1.1rem;'>Şifrenizi sıfırlamak için aşağıdaki butona tıklayın:</p>")
                .append("<div style='text-align:center; margin:30px 0;'>")
                .append("<a href='").append(link)
                .append("' style='background:#fbc401; color:#000; padding:12px 20px; text-decoration:none; border-radius:8px; font-size:1rem;'>Şifreyi Sıfırla</a>")
                .append("</div>")
                .append("<p style='color:#aaa;'>Bu link 1 saat geçerlidir ve tek kullanımlıktır.</p>")
                .append("<p style='color:#aaa;'>Bu talebi siz oluşturmadıysanız bu e-postayı yok sayabilirsiniz.</p>")
                .append("<p style='margin-top:30px; color:#888;'>Saygılarımızla,<br/>OLDB Ekibi</p>")
                .append("</div></div>")
                .toString();
    }
}
