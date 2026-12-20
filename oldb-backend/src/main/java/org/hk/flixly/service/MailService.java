package org.hk.flixly.service;

import jakarta.mail.internet.MimeMessage;
import org.hk.flixly.config.AuthAppProperties;
import org.hk.flixly.model.MailRequest;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.stereotype.Service;

@Service
public class MailService {

    private final JavaMailSender mailSender;
    private final AuthAppProperties authAppProperties;
    private final String springMailUsername;
    private final String springMailPassword;
    private final String springMailHost;
    private final boolean smtpAuth;

    public MailService(
            JavaMailSender mailSender,
            AuthAppProperties authAppProperties,
            @Value("${spring.mail.username:}") String springMailUsername,
            @Value("${spring.mail.password:}") String springMailPassword,
            @Value("${spring.mail.host:}") String springMailHost,
            @Value("${spring.mail.properties.mail.smtp.auth:true}") boolean smtpAuth
    ) {
        this.mailSender = mailSender;
        this.authAppProperties = authAppProperties;
        this.springMailUsername = springMailUsername;
        this.springMailPassword = springMailPassword;
        this.springMailHost = springMailHost;
        this.smtpAuth = smtpAuth;
    }

    /**
     * Host is required. Credentials are required only when SMTP auth is on.
     * Mailpit and other local catchers can run with auth disabled — never invent secrets.
     */
    public boolean isConfigured() {
        if (springMailHost == null || springMailHost.isBlank()) {
            return false;
        }
        if (!smtpAuth) {
            return true;
        }
        return springMailUsername != null && !springMailUsername.isBlank()
                && springMailPassword != null && !springMailPassword.isBlank();
    }

    public void sendSimpleEmail(MailRequest request) {
        ensureConfigured();
        SimpleMailMessage message = new SimpleMailMessage();
        message.setFrom(resolveFromAddress());
        message.setTo(request.getTo());
        message.setSubject(request.getSubject());
        message.setText(request.getBody());
        mailSender.send(message);
    }

    public void sendHtmlEmail(MailRequest request) {
        ensureConfigured();
        try {
            MimeMessage message = mailSender.createMimeMessage();
            MimeMessageHelper helper = new MimeMessageHelper(
                    message,
                    MimeMessageHelper.MULTIPART_MODE_MIXED_RELATED,
                    "UTF-8"
            );
            helper.setFrom(resolveFromAddress());
            helper.setTo(request.getTo());
            helper.setSubject(request.getSubject());
            helper.setText(request.getBody(), true);
            mailSender.send(message);
        } catch (Exception e) {
            throw new RuntimeException("HTML e-posta gönderilemedi", e);
        }
    }

    private void ensureConfigured() {
        if (!isConfigured()) {
            throw new IllegalStateException(
                    smtpAuth
                            ? "SMTP yapılandırılmamış. SPRING_MAIL_HOST / SPRING_MAIL_USERNAME / SPRING_MAIL_PASSWORD gerekli."
                            : "SMTP yapılandırılmamış. SPRING_MAIL_HOST gerekli.");
        }
    }

    private String resolveFromAddress() {
        if (authAppProperties.getMailFrom() != null && !authAppProperties.getMailFrom().isBlank()) {
            return authAppProperties.getMailFrom();
        }
        if (springMailUsername != null && !springMailUsername.isBlank()) {
            return "OLDB <" + springMailUsername + ">";
        }
        return "OLDB <noreply@localhost>";
    }
}
