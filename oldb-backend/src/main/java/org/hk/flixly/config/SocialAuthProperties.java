package org.hk.flixly.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

@Component
@ConfigurationProperties(prefix = "auth")
public class SocialAuthProperties {

    private final Google google = new Google();
    private final Apple apple = new Apple();

    public Google getGoogle() {
        return google;
    }

    public Apple getApple() {
        return apple;
    }

    public static class Google {
        private boolean enabled;
        /** Comma-separated OAuth client IDs (Web / iOS / Android). */
        private String clientIds = "";

        public boolean isEnabled() {
            return enabled;
        }

        public void setEnabled(boolean enabled) {
            this.enabled = enabled;
        }

        public String getClientIds() {
            return clientIds;
        }

        public void setClientIds(String clientIds) {
            this.clientIds = clientIds;
        }
    }

    public static class Apple {
        private boolean enabled;
        /** Comma-separated Services ID / bundle IDs used as JWT audience. */
        private String clientIds = "";
        /** Services ID used for token endpoint (code exchange / revoke). */
        private String servicesId = "";
        private String teamId = "";
        private String keyId = "";
        /**
         * PKCS8 EC private key PEM (AuthKey_XXX.p8 contents). Env only — never commit.
         * Newlines may be escaped as {@code \n}.
         */
        private String privateKeyPem = "";
        /**
         * Base64-encoded 32-byte AES key for encrypting Apple refresh tokens at rest.
         * Required to persist tokens for future revoke / account deletion.
         */
        private String tokenEncryptionKey = "";

        public boolean isEnabled() {
            return enabled;
        }

        public void setEnabled(boolean enabled) {
            this.enabled = enabled;
        }

        public String getClientIds() {
            return clientIds;
        }

        public void setClientIds(String clientIds) {
            this.clientIds = clientIds;
        }

        public String getServicesId() {
            return servicesId;
        }

        public void setServicesId(String servicesId) {
            this.servicesId = servicesId;
        }

        public String getTeamId() {
            return teamId;
        }

        public void setTeamId(String teamId) {
            this.teamId = teamId;
        }

        public String getKeyId() {
            return keyId;
        }

        public void setKeyId(String keyId) {
            this.keyId = keyId;
        }

        public String getPrivateKeyPem() {
            return privateKeyPem;
        }

        public void setPrivateKeyPem(String privateKeyPem) {
            this.privateKeyPem = privateKeyPem;
        }

        public String getTokenEncryptionKey() {
            return tokenEncryptionKey;
        }

        public void setTokenEncryptionKey(String tokenEncryptionKey) {
            this.tokenEncryptionKey = tokenEncryptionKey;
        }
    }
}
