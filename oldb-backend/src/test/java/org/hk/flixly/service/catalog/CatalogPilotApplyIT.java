package org.hk.flixly.service.catalog;

import org.hk.flixly.model.CatalogPilotImportReportDto;
import org.hk.flixly.repository.AuthorRepository;
import org.hk.flixly.repository.BookRepository;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.MethodOrderer;
import org.junit.jupiter.api.Order;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestMethodOrder;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.TestPropertySource;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Real APPLY against mydatabase_pilot_test. Enable with -Dpilot.apply.it=true.
 * Does not touch the production catalog database.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@TestPropertySource(properties = {
        "catalog.pilot.apply-enabled=true",
        "catalog.pilot.apply-new-only=true",
        "catalog.pilot.expect-new=52",
        "catalog.pilot.expect-matched-bucket=23",
        "catalog.pilot.abort-on-count-mismatch=true",
        "catalog.openlibrary.import-on-empty=false",
        "spring.flyway.enabled=false",
        "spring.jpa.hibernate.ddl-auto=update"
})
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
class CatalogPilotApplyIT {

    @DynamicPropertySource
    static void datasource(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url",
                () -> System.getProperty("pilot.it.jdbc",
                        "jdbc:postgresql://localhost:5432/mydatabase_pilot_test"));
        registry.add("spring.datasource.username",
                () -> System.getProperty("pilot.it.user", "myuser"));
        registry.add("spring.datasource.password",
                () -> System.getProperty("pilot.it.password", "mypassword"));
    }

    @Autowired
    CatalogPilotImportService pilotImportService;
    @Autowired
    BookRepository bookRepository;
    @Autowired
    AuthorRepository authorRepository;
    @Autowired
    JdbcTemplate jdbcTemplate;

    private static long booksBefore;
    private static long authorsBefore;
    private static long linkedBefore;
    private static int createdNew;

    @Test
    @Order(1)
    void dryRunMatchesExpectedCounts() {
        Assumptions.assumeTrue("true".equalsIgnoreCase(System.getProperty("pilot.apply.it")),
                "set -Dpilot.apply.it=true to run");

        booksBefore = bookRepository.count();
        authorsBefore = authorRepository.count();
        linkedBefore = countLinked();

        CatalogPilotImportReportDto dry = pilotImportService.dryRun("it-dry");
        assertEquals(75, dry.getSeedSize());
        assertEquals(52, dry.getCreatedNew(), dry.toString());
        assertEquals(23, dry.getMatched() + dry.getWouldUpdate(), dry.toString());
        assertEquals(0, dry.getAmbiguous());
        assertEquals(0, dry.getInvalid());
        assertEquals(40, linkedBefore);
    }

    @Test
    @Order(2)
    void applyCreatesOnlyNewBooks() {
        Assumptions.assumeTrue("true".equalsIgnoreCase(System.getProperty("pilot.apply.it")));

        CatalogPilotImportReportDto report = pilotImportService.apply("it-apply");
        createdNew = report.getCreatedNew();
        assertEquals(52, createdNew);
        assertEquals(booksBefore + 52, bookRepository.count());
        assertTrue(authorRepository.count() > authorsBefore);
        assertEquals(linkedBefore, countLinked(), "user-linked book ids must stay intact");
        assertEquals(0, jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM books WHERE source = 'PILOT_SEED' AND cover_url IS NOT NULL",
                Integer.class));
    }

    @Test
    @Order(3)
    void secondApplyBlockedByLatchAndDryRunShowsNoNew() {
        Assumptions.assumeTrue("true".equalsIgnoreCase(System.getProperty("pilot.apply.it")));

        CatalogPilotImportReportDto dry = pilotImportService.dryRun("it-dry-2");
        assertEquals(0, dry.getCreatedNew(), "repeat dry-run must not propose NEW duplicates");
        assertEquals(75, dry.getMatched() + dry.getWouldUpdate());

        assertThrows(IllegalStateException.class, () -> pilotImportService.apply("it-apply-2"));
        assertEquals(booksBefore + createdNew, bookRepository.count(), "no duplicate rows on blocked re-apply");
        assertEquals(linkedBefore, countLinked());
    }

    private long countLinked() {
        Long n = jdbcTemplate.queryForObject(
                "SELECT COUNT(DISTINCT book_id) FROM user_book_map", Long.class);
        return n != null ? n : 0L;
    }
}
