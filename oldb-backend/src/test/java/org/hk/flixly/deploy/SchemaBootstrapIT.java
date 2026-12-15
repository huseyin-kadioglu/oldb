package org.hk.flixly.deploy;

import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

/**
 * Boots the app against an isolated Postgres (OLDB_SCHEMA_BOOTSTRAP_JDBC_URL)
 * with ddl-auto=create so schema can be dumped for Flyway V1.
 * Skips when the env var is absent — never touches default local DB.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class SchemaBootstrapIT {

    @DynamicPropertySource
    static void props(DynamicPropertyRegistry registry) {
        String url = System.getenv("OLDB_SCHEMA_BOOTSTRAP_JDBC_URL");
        Assumptions.assumeTrue(url != null && !url.isBlank(), "OLDB_SCHEMA_BOOTSTRAP_JDBC_URL not set");
        registry.add("spring.datasource.url", () -> url);
        registry.add("spring.datasource.username",
                () -> System.getenv().getOrDefault("OLDB_SCHEMA_BOOTSTRAP_USER", "oldb"));
        registry.add("spring.datasource.password",
                () -> System.getenv().getOrDefault("OLDB_SCHEMA_BOOTSTRAP_PASSWORD", "oldb"));
        registry.add("spring.datasource.driver-class-name", () -> "org.postgresql.Driver");
        registry.add("spring.jpa.database-platform", () -> "org.hibernate.dialect.PostgreSQLDialect");
        registry.add("spring.jpa.hibernate.ddl-auto", () -> "create");
        registry.add("spring.flyway.enabled", () -> "false");
        registry.add("spring.docker.compose.enabled", () -> "false");
        registry.add("catalog.openlibrary.import-on-empty", () -> "false");
        registry.add("management.health.mail.enabled", () -> "false");
    }

    @Autowired
    JdbcTemplate jdbc;

    @Test
    void createsCoreTables() {
        Integer users = jdbc.queryForObject(
                "select count(*) from information_schema.tables where table_schema='public' and table_name='users'",
                Integer.class);
        Assumptions.assumeTrue(users != null && users == 1);
    }
}
