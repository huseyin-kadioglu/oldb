package org.hk.flixly;

import java.net.URI;
import java.util.Base64;
import org.springframework.core.env.Environment;

// Run before creating the datasource or running Flyway.
final class EnvironmentCheck {
    static void verify(Environment env) {
        String[] profiles = env.getActiveProfiles();
        if (profiles.length == 0) profiles = env.getDefaultProfiles();
        if (profiles.length != 1 || !(profiles[0].equals("local") || profiles[0].equals("prod"))) {
            throw new IllegalStateException("Start with exactly one profile: local or prod");
        }
        boolean prod = profiles[0].equals("prod");
        String url = env.getRequiredProperty("spring.datasource.url");
        if (prod) {
            if (!url.equals("jdbc:postgresql://db:5432/oldb_prod")
                    || !"oldb_prod".equals(env.getProperty("spring.datasource.username"))) {
                throw new IllegalStateException("Expected isolated oldb_prod database and role");
            }
            URI origin = URI.create(env.getRequiredProperty("APP_PUBLIC_BASE_URL"));
            if (!"https".equals(origin.getScheme()) || origin.getHost() == null
                    || !origin.getHost().contains(".") || origin.getHost().equals("127.0.0.1")
                    || !origin.getHost().equals(env.getProperty("OLD_B_DOMAIN"))) {
                throw new IllegalStateException("Configure HTTPS origin and OLD_B_DOMAIN");
            }
        } else if (!url.matches("jdbc:postgresql://localhost:5432/(oldb_local|mydatabase)")) {
            throw new IllegalStateException("Expected local PostgreSQL database");
        }
        if (env.getRequiredProperty("spring.datasource.password").isBlank()
                || Base64.getDecoder().decode(env.getRequiredProperty("security.jwt.secret-key")).length < 32) {
            throw new IllegalStateException("Set database password and a Base64 JWT key of at least 32 bytes");
        }
    }
}
