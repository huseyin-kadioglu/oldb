package org.hk.flixly.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

@Component
@ConfigurationProperties(prefix = "app.auth")
public class AuthAppProperties {

    /**
     * Base URL for activation links (token appended as ?token=...).
     * Example: http://localhost:8080/api/auth/activate
     */
    private String activationBaseUrl = "http://localhost:8080/api/auth/activate";

    /** Where the activation success HTML "Login" button points. */
    private String frontendLoginUrl = "http://localhost:3000/login";

    /**
     * Password-reset deep/web link template. Must contain {token}.
     * Example: http://localhost:8081/reset-password?token={token}
     */
    private String passwordResetUrlTemplate = "http://localhost:8081/reset-password?token={token}";

    /** From header for outbound mail when spring.mail.username is set. */
    private String mailFrom;

    public String getActivationBaseUrl() {
        return activationBaseUrl;
    }

    public void setActivationBaseUrl(String activationBaseUrl) {
        this.activationBaseUrl = activationBaseUrl;
    }

    public String getFrontendLoginUrl() {
        return frontendLoginUrl;
    }

    public void setFrontendLoginUrl(String frontendLoginUrl) {
        this.frontendLoginUrl = frontendLoginUrl;
    }

    public String getPasswordResetUrlTemplate() {
        return passwordResetUrlTemplate;
    }

    public void setPasswordResetUrlTemplate(String passwordResetUrlTemplate) {
        this.passwordResetUrlTemplate = passwordResetUrlTemplate;
    }

    public String getMailFrom() {
        return mailFrom;
    }

    public void setMailFrom(String mailFrom) {
        this.mailFrom = mailFrom;
    }
}
