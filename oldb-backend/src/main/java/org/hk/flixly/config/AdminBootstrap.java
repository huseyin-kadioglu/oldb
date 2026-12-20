package org.hk.flixly.config;

import org.hk.flixly.model.UserEntity;
import org.hk.flixly.model.enums.UserRole;
import org.hk.flixly.repository.UserRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

/**
 * Ensures a local staff admin exists for panel access.
 * Login: email {@code admin@oldb.local} / password {@code admin}
 * Also elevates the founder account when present.
 */
@Component
public class AdminBootstrap implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(AdminBootstrap.class);
    private static final String FOUNDER_EMAIL = "huseyinavnikadioglu@gmail.com";
    private static final String LOCAL_ADMIN_EMAIL = "admin@oldb.local";
    private static final String LOCAL_ADMIN_USERNAME = "admin";
    private static final String LOCAL_ADMIN_PASSWORD = "admin";

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final Environment environment;

    public AdminBootstrap(
            UserRepository userRepository,
            PasswordEncoder passwordEncoder,
            Environment environment
    ) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.environment = environment;
    }

    @Override
    public void run(ApplicationArguments args) {
        if (environment.acceptsProfiles(Profiles.of("prod"))) {
            log.info("Skipping local admin bootstrap in prod");
            return;
        }
        ensureLocalAdmin();
        userRepository.findByEmail(FOUNDER_EMAIL).ifPresentOrElse(user -> {
            if (!UserRole.isAdmin(user.getRole())) {
                user.setRole(UserRole.ADMIN.name());
                userRepository.save(user);
                log.info("Founder account elevated to ADMIN: {}", FOUNDER_EMAIL);
            }
        }, () -> log.debug("Founder account not found yet: {}", FOUNDER_EMAIL));
    }

    private void ensureLocalAdmin() {
        userRepository.findByEmail(LOCAL_ADMIN_EMAIL).ifPresentOrElse(user -> {
            boolean dirty = false;
            if (!UserRole.isAdmin(user.getRole())) {
                user.setRole(UserRole.ADMIN.name());
                dirty = true;
            }
            if (!user.isStatus()) {
                user.setStatus(true);
                dirty = true;
            }
            if (dirty) {
                userRepository.save(user);
                log.info("Local admin ensured ADMIN+active: {}", LOCAL_ADMIN_EMAIL);
            }
        }, () -> {
            if (userRepository.findByUsername(LOCAL_ADMIN_USERNAME).isPresent()) {
                log.warn("Username '{}' taken; skip creating {}", LOCAL_ADMIN_USERNAME, LOCAL_ADMIN_EMAIL);
                return;
            }
            UserEntity admin = UserEntity.builder()
                    .email(LOCAL_ADMIN_EMAIL)
                    .username(LOCAL_ADMIN_USERNAME)
                    .fullName("OLDB Admin")
                    .password(passwordEncoder.encode(LOCAL_ADMIN_PASSWORD))
                    .role(UserRole.ADMIN.name())
                    .authProvider("EMAIL")
                    .status(true)
                    .contributionPoint(0)
                    .build();
            userRepository.save(admin);
            log.info("Created local admin {} / password '{}'", LOCAL_ADMIN_EMAIL, LOCAL_ADMIN_PASSWORD);
        });
    }
}
