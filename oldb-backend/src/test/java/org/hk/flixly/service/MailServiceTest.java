package org.hk.flixly.service;

import org.hk.flixly.config.AuthAppProperties;
import org.junit.jupiter.api.Test;
import org.springframework.mail.javamail.JavaMailSender;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;

class MailServiceTest {

    @Test
    void mailpitWithoutCredentialsIsConfiguredWhenAuthDisabled() {
        MailService service = new MailService(
                mock(JavaMailSender.class),
                new AuthAppProperties(),
                "",
                "",
                "localhost",
                false
        );
        assertTrue(service.isConfigured());
    }

    @Test
    void smtpAuthRequiresUsernameAndPassword() {
        MailService missing = new MailService(
                mock(JavaMailSender.class),
                new AuthAppProperties(),
                "",
                "",
                "smtp.example.com",
                true
        );
        assertFalse(missing.isConfigured());

        MailService ready = new MailService(
                mock(JavaMailSender.class),
                new AuthAppProperties(),
                "noreply@example.com",
                "secret",
                "smtp.example.com",
                true
        );
        assertTrue(ready.isConfigured());
    }

    @Test
    void missingHostIsNeverConfigured() {
        MailService service = new MailService(
                mock(JavaMailSender.class),
                new AuthAppProperties(),
                "user",
                "pass",
                "",
                false
        );
        assertFalse(service.isConfigured());
    }
}
