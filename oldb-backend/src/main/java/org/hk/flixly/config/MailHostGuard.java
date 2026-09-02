package org.hk.flixly.config;

final class MailHostGuard {

    private MailHostGuard() {
    }

    static void rejectGmailSmtp(String host) {
        if (host != null && host.toLowerCase().contains("gmail.com")) {
            throw new IllegalStateException(
                    "Bu profil Gmail SMTP kullanamaz. Local/test için Mailpit (localhost:1025) kullanın."
            );
        }
    }

    static void requireMailpit(String host) {
        rejectGmailSmtp(host);
        if (host == null || host.isBlank()) {
            return;
        }
        String normalized = host.trim().toLowerCase();
        if (!normalized.equals("localhost") && !normalized.equals("127.0.0.1")) {
            throw new IllegalStateException(
                    "Local profil gerçek SMTP kullanamaz. Mailpit (localhost:1025) kullanın."
            );
        }
    }
}
