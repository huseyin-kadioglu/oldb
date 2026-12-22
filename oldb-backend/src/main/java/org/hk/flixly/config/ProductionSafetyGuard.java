package org.hk.flixly.config;

import org.hk.flixly.repository.UserRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Fail-closed startup checks for the prod profile.
 * Prevents boot with missing secrets, localhost URLs, or unsafe ddl-auto.
 */
@Component
@Profile("prod")
public class ProductionSafetyGuard implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(ProductionSafetyGuard.class);
    private static final String DEV_JWT = "ZGV2LW9ubHktb2xkYi1qd3Qtc2VjcmV0LWtleS0zMi1ieXRlcyEh";

    private final Environment environment;
    private final UserRepository userRepository;

    @Value("${security.jwt.secret-key:}")
    private String jwtSecret;

    @Value("${spring.datasource.url:}")
    private String datasourceUrl;

    @Value("${spring.jpa.hibernate.ddl-auto:validate}")
    private String ddlAuto;

    @Value("${spring.flyway.enabled:true}")
    private boolean flywayEnabled;

    @Value("${app.auth.activation-base-url:}")
    private String activationBaseUrl;

    @Value("${app.auth.frontend-login-url:}")
    private String frontendLoginUrl;

    @Value("${app.auth.password-reset-url-template:}")
    private String passwordResetUrlTemplate;

    @Value("${app.cors.allowed-origin-patterns:}")
    private String corsPatterns;

    @Value("${spring.mail.host:}")
    private String mailHost;

    @Value("${app.upload.dir:uploads}")
    private String uploadDir;

    public ProductionSafetyGuard(Environment environment, UserRepository userRepository) {
        this.environment = environment;
        this.userRepository = userRepository;
    }

    @Override
    public void run(ApplicationArguments args) {
        List<String> errors = new ArrayList<>();

        if (jwtSecret == null || jwtSecret.isBlank() || jwtSecret.equals(DEV_JWT) || jwtSecret.length() < 32) {
            errors.add("SECURITY_JWT_SECRET_KEY missing, too short, or still the local default");
        }
        if (isBlank(datasourceUrl) || looksLocal(datasourceUrl)) {
            errors.add("SPRING_DATASOURCE_URL must be set to the private Docker Postgres host (not localhost)");
        }
        if (!"validate".equalsIgnoreCase(ddlAuto) && !"none".equalsIgnoreCase(ddlAuto)) {
            errors.add("spring.jpa.hibernate.ddl-auto must be validate (or none) in prod, was: " + ddlAuto);
        }
        if (!flywayEnabled) {
            errors.add("spring.flyway.enabled must be true in prod");
        }
        if (isBlank(activationBaseUrl) || looksLocal(activationBaseUrl) || !activationBaseUrl.startsWith("https://")) {
            errors.add("APP_AUTH_ACTIVATION_BASE_URL must be a public https URL");
        }
        if (isBlank(passwordResetUrlTemplate)
                || looksLocal(passwordResetUrlTemplate)
                || !passwordResetUrlTemplate.contains("{token}")
                || !(passwordResetUrlTemplate.startsWith("https://") || passwordResetUrlTemplate.startsWith("oldb://"))) {
            errors.add("APP_AUTH_PASSWORD_RESET_URL_TEMPLATE must be https (preferred) or oldb:// and contain {token}");
        }
        if (isBlank(frontendLoginUrl) || looksLocal(frontendLoginUrl)) {
            errors.add("APP_AUTH_FRONTEND_LOGIN_URL must not use localhost (use oldb:// or https landing)");
        }
        if (isBlank(corsPatterns) || looksLocal(corsPatterns)) {
            errors.add("APP_CORS_ALLOWED_ORIGIN_PATTERNS must be explicit production origins (no localhost)");
        }
        if (isBlank(mailHost) || "localhost".equalsIgnoreCase(mailHost) || "127.0.0.1".equals(mailHost)) {
            errors.add("SPRING_MAIL_HOST must be a real SMTP host in prod");
        }
        String mailUser = environment.getProperty("SPRING_MAIL_USERNAME",
                environment.getProperty("spring.mail.username", ""));
        String mailPass = environment.getProperty("SPRING_MAIL_PASSWORD",
                environment.getProperty("spring.mail.password", ""));
        if (isBlank(mailUser) || isBlank(mailPass)) {
            errors.add("SPRING_MAIL_USERNAME and SPRING_MAIL_PASSWORD are required in prod");
        }
        // Many SMTP providers use a non-address login (e.g. "apikey", "resend"); the From header
        // must then come from APP_AUTH_MAIL_FROM on a domain verified with the provider.
        String mailFrom = environment.getProperty("app.auth.mail-from", "");
        if (isBlank(mailFrom) || !mailFrom.contains("@") || mailFrom.toLowerCase(Locale.ROOT).contains("example.com")) {
            errors.add("APP_AUTH_MAIL_FROM must be a real sender address on a domain verified with the SMTP provider");
        }
        if (userRepository.findByEmail("admin@oldb.local").isPresent()) {
            errors.add("Default bootstrap admin admin@oldb.local must not exist in prod");
        }
        if (isBlank(uploadDir) || "uploads".equals(uploadDir)) {
            // warn-level only if relative default — still allow absolute path override check
            if (!uploadDir.startsWith("/") && !uploadDir.contains(":")) {
                errors.add("APP_UPLOAD_DIR must be an absolute persistent path in prod (e.g. /var/oldb/uploads)");
            }
        }

        String required = environment.getProperty("SPRING_DATASOURCE_PASSWORD",
                environment.getProperty("spring.datasource.password", ""));
        if (isBlank(required) || "mypassword".equals(required) || "oldb".equals(required)) {
            errors.add("SPRING_DATASOURCE_PASSWORD missing or still a known local default");
        }

        if (!errors.isEmpty()) {
            errors.forEach(e -> log.error("PROD SAFETY: {}", e));
            throw new IllegalStateException("Production safety checks failed:\n - " + String.join("\n - ", errors));
        }
        log.info("Production safety checks passed (ddl-auto={}, flyway={})", ddlAuto, flywayEnabled);
    }

    private static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }

    private static boolean looksLocal(String value) {
        String v = value.toLowerCase(Locale.ROOT);
        return v.contains("localhost") || v.contains("127.0.0.1") || v.contains("0.0.0.0");
    }
}
