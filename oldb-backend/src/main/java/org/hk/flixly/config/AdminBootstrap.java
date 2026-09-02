package org.hk.flixly.config;

import org.hk.flixly.model.enums.UserRole;
import org.hk.flixly.repository.UserRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

/**
 * Kurucu hesabını her açılışta ADMIN rolüne yükseltir.
 * Adres repoda tutulmaz: APP_FOUNDER_EMAIL / app.founder-email.
 */
@Component
public class AdminBootstrap implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(AdminBootstrap.class);

    private final UserRepository userRepository;
    private final String founderEmail;

    public AdminBootstrap(
            UserRepository userRepository,
            @Value("${app.founder-email:}") String founderEmail
    ) {
        this.userRepository = userRepository;
        this.founderEmail = founderEmail == null ? "" : founderEmail.trim();
    }

    @Override
    public void run(ApplicationArguments args) {
        if (founderEmail.isEmpty()) {
            log.info("APP_FOUNDER_EMAIL tanımlı değil; admin bootstrap atlandı.");
            return;
        }
        userRepository.findByEmail(founderEmail).ifPresentOrElse(user -> {
            if (!UserRole.isAdmin(user.getRole())) {
                user.setRole(UserRole.ADMIN.name());
                userRepository.save(user);
                log.info("Founder account elevated to ADMIN");
            }
        }, () -> log.warn("Founder account not found yet"));
    }
}
