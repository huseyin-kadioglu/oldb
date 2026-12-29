package org.hk.flixly;

import org.junit.jupiter.api.Test;
import org.springframework.mock.env.MockEnvironment;
import static org.junit.jupiter.api.Assertions.*;

class EnvironmentCheckTest {
    private MockEnvironment config(String profile, String url) {
        MockEnvironment env = new MockEnvironment()
                .withProperty("spring.datasource.url", url)
                .withProperty("spring.datasource.username", "oldb_prod")
                .withProperty("spring.datasource.password", "test-only")
                .withProperty("security.jwt.secret-key", java.util.Base64.getEncoder().encodeToString(new byte[32]));
        env.setActiveProfiles(profile);
        return env;
    }

    @Test void defaultProfileLoadsLocalSettingsWithoutStartingPostgres() {
        try (var context = new org.springframework.context.support.GenericApplicationContext()) {
            var env = context.getEnvironment();
            org.springframework.test.context.support.TestPropertySourceUtils.addInlinedPropertiesToEnvironment(context,
                    "LOCAL_DB_NAME=oldb_local", "LOCAL_DB_USER=oldb_local", "LOCAL_DB_PASSWORD=test-only",
                    "LOCAL_JWT_SECRET=" + java.util.Base64.getEncoder().encodeToString(new byte[32]));
            new org.springframework.boot.test.context.ConfigDataApplicationContextInitializer().initialize(context);
            EnvironmentCheck.verify(env);
            assertEquals("jdbc:postgresql://localhost:5432/oldb_local", env.getProperty("spring.datasource.url"));
            assertEquals("false", env.getProperty("spring.flyway.enabled"));
        }
    }

    @Test void rejectsCrossedDatabasesAndProfiles() {
        assertThrows(IllegalStateException.class, () -> EnvironmentCheck.verify(config("local", "jdbc:postgresql://db:5432/oldb_prod")));
        assertThrows(IllegalStateException.class, () -> EnvironmentCheck.verify(config("prod", "jdbc:postgresql://localhost:5432/mydatabase")));
        MockEnvironment env = config("local", "jdbc:postgresql://localhost:5432/oldb_local");
        EnvironmentCheck.verify(env);
        env.setActiveProfiles("local", "prod");
        assertThrows(IllegalStateException.class, () -> EnvironmentCheck.verify(env));
    }

    @Test void productionRequiresDomainAndCredentials() {
        MockEnvironment env = config("prod", "jdbc:postgresql://db:5432/oldb_prod");
        assertThrows(IllegalStateException.class, () -> EnvironmentCheck.verify(env));
        env.withProperty("APP_PUBLIC_BASE_URL", "https://books.example.org").withProperty("OLD_B_DOMAIN", "books.example.org");
        EnvironmentCheck.verify(env);
        env.withProperty("spring.datasource.password", "");
        assertThrows(IllegalStateException.class, () -> EnvironmentCheck.verify(env));
    }
}
