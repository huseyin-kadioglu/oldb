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

    public MailService(
            JavaMailSender mailSender,
            AuthAppProperties authAppProperties,
            @Value("${spring.mail.username:}") String springMailUsername
    ) {
        this.mailSender = mailSender;
        this.authAppProperties = authAppProperties;
        this.springMailUsername = springMailUsername;
    }

    public void sendSimpleEmail(MailRequest request) {
        SimpleMailMessage message = new SimpleMailMessage();
        message.setFrom(resolveFromAddress());
        message.setTo(request.getTo());
        message.setSubject(request.getSubject());
        message.setText(request.getBody());
        mailSender.send(message);
    }

    public void sendHtmlEmail(MailRequest request) {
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
