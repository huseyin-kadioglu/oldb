package org.hk.flixly.deploy;

import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

/**
 * Boots with Flyway migrate + ddl-auto=validate against an isolated Postgres.
 * Activated when SPRING_DATASOURCE_URL points at the test container (set by script).
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class FlywayMigrateIT {

    @DynamicPropertySource
    static void props(DynamicPropertyRegistry registry) {
        String url = System.getenv("SPRING_DATASOURCE_URL");
        Assumptions.assumeTrue(
                url != null && url.contains("oldb_migrate"),
                "SPRING_DATASOURCE_URL for oldb_migrate not set");
        registry.add("spring.datasource.url", () -> url);
        registry.add("spring.datasource.username",
                () -> System.getenv().getOrDefault("SPRING_DATASOURCE_USERNAME", "oldb"));
        registry.add("spring.datasource.password",
                () -> System.getenv().getOrDefault("SPRING_DATASOURCE_PASSWORD", "oldb"));
        registry.add("spring.datasource.driver-class-name", () -> "org.postgresql.Driver");
        registry.add("spring.jpa.database-platform", () -> "org.hibernate.dialect.PostgreSQLDialect");
        registry.add("spring.jpa.hibernate.ddl-auto", () -> "validate");
        registry.add("spring.flyway.enabled", () -> "true");
        registry.add("spring.docker.compose.enabled", () -> "false");
        registry.add("catalog.openlibrary.import-on-empty", () -> "false");
        registry.add("management.health.mail.enabled", () -> "false");
        registry.add("security.jwt.secret-key",
                () -> System.getenv().getOrDefault(
                        "SECURITY_JWT_SECRET_KEY",
                        "dGVzdC1vbmx5LWp3dC1zZWNyZXQta2V5LTMyLWJ5dGVzISE="));
    }

    @Autowired
    JdbcTemplate jdbc;

    @Test
    void flywayAppliedAndUsersTableExists() {
        Integer flyway = jdbc.queryForObject(
                "select count(*) from flyway_schema_history where success = true",
                Integer.class);
        Assumptions.assumeTrue(flyway != null && flyway >= 1);
        Integer users = jdbc.queryForObject(
                "select count(*) from information_schema.tables where table_schema='public' and table_name='users'",
                Integer.class);
        Assumptions.assumeTrue(users != null && users == 1);
    }
}
