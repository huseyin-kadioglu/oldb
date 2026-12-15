package org.hk.flixly.config;

import org.junit.jupiter.api.Test;
import org.springframework.boot.DefaultApplicationArguments;
import org.springframework.mock.env.MockEnvironment;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;

class ProductionSafetyGuardTest {

    @Test
    void rejectsLocalhostDatasource() throws Exception {
        ProductionSafetyGuard guard = guardWith(
                "super-secret-jwt-key-at-least-32b!",
                "jdbc:postgresql://localhost:5432/oldb",
                "validate",
                true,
                "https://api.example.com/api/auth/activate",
                "oldb://home",
                "https://api.example.com/reset-password?token={token}",
                "https://api.example.com",
                "smtp.example.com",
                "/var/oldb/uploads",
                "not-default-password"
        );
        assertThrows(IllegalStateException.class, () -> guard.run(new DefaultApplicationArguments()));
    }

    @Test
    void acceptsHardenedProdShape() throws Exception {
        ProductionSafetyGuard guard = guardWith(
                "super-secret-jwt-key-at-least-32b!",
                "jdbc:postgresql://db:5432/oldb",
                "validate",
                true,
                "https://api.example.com/api/auth/activate",
                "oldb://home",
                "https://api.example.com/reset-password?token={token}",
                "https://api.example.com",
                "smtp.example.com",
                "/var/oldb/uploads",
                "not-default-password"
        );
        assertDoesNotThrow(() -> guard.run(new DefaultApplicationArguments()));
    }

    private static ProductionSafetyGuard guardWith(
            String jwt,
            String jdbc,
            String ddl,
            boolean flyway,
            String activation,
            String login,
            String reset,
            String cors,
            String mail,
            String upload,
            String dbPassword
    ) throws Exception {
        MockEnvironment env = new MockEnvironment();
        env.setProperty("spring.datasource.password", dbPassword);
        ProductionSafetyGuard guard = new ProductionSafetyGuard(env);
        set(guard, "jwtSecret", jwt);
        set(guard, "datasourceUrl", jdbc);
        set(guard, "ddlAuto", ddl);
        set(guard, "flywayEnabled", flyway);
        set(guard, "activationBaseUrl", activation);
        set(guard, "frontendLoginUrl", login);
        set(guard, "passwordResetUrlTemplate", reset);
        set(guard, "corsPatterns", cors);
        set(guard, "mailHost", mail);
        set(guard, "uploadDir", upload);
        return guard;
    }

    private static void set(Object target, String field, Object value) throws Exception {
        var f = ProductionSafetyGuard.class.getDeclaredField(field);
        f.setAccessible(true);
        f.set(target, value);
    }
}
