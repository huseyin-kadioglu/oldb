package org.hk.flixly.service.catalog;

import org.hk.flixly.model.CatalogPilotImportReportDto;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.TestPropertySource;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * Live dry-run against production catalog DB (no APPLY).
 * Enable with -Dpilot.live.dryrun=true
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@TestPropertySource(properties = {
        "catalog.pilot.apply-enabled=false",
        "catalog.openlibrary.import-on-empty=false",
        "spring.flyway.enabled=false",
        "spring.jpa.hibernate.ddl-auto=update"
})
class CatalogPilotLiveDryRunIT {

    @DynamicPropertySource
    static void datasource(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url",
                () -> System.getProperty("pilot.it.jdbc",
                        "jdbc:postgresql://localhost:5432/mydatabase"));
        registry.add("spring.datasource.username",
                () -> System.getProperty("pilot.it.user", "myuser"));
        registry.add("spring.datasource.password",
                () -> System.getProperty("pilot.it.password", "mypassword"));
    }

    @Autowired
    CatalogPilotImportService pilotImportService;
    @Autowired
    CatalogLanguageAuditService languageAuditService;

    @Test
    void liveDryRunAndLanguageAudit() throws Exception {
        Assumptions.assumeTrue("true".equalsIgnoreCase(System.getProperty("pilot.live.dryrun")),
                "set -Dpilot.live.dryrun=true to run");

        CatalogPilotImportReportDto dry = pilotImportService.dryRun("live-dry");
        String summary = String.format(
                "LIVE_DRY_RUN seed=%d NEW=%d MATCHED=%d UPDATE=%d AMBIGUOUS=%d INVALID=%d userLinked=%d%n",
                dry.getSeedSize(), dry.getCreatedNew(), dry.getMatched(), dry.getWouldUpdate(),
                dry.getAmbiguous(), dry.getInvalid(), dry.getProtectedUserLinkedBooks());
        Files.writeString(Path.of("target/pilot-live-dry-run-summary.txt"), summary);
        System.out.print(summary);

        assertEquals(75, dry.getSeedSize());
        assertEquals(52, dry.getCreatedNew(), summary);
        assertEquals(23, dry.getMatched() + dry.getWouldUpdate(), summary);
        assertEquals(0, dry.getAmbiguous(), summary);
        assertEquals(0, dry.getInvalid(), summary);

        var lang = languageAuditService.dryRunReport();
        Files.writeString(Path.of("target/language-audit-dry-run.json"),
                new com.fasterxml.jackson.databind.ObjectMapper()
                        .writerWithDefaultPrettyPrinter()
                        .writeValueAsString(lang));
        System.out.println("LANGUAGE_AUDIT suggestedFixes=" + lang.get("suggestedCatalogLanguageFixes")
                + " turScript=" + lang.get("turkishScriptTitleCount")
                + " turLang=" + lang.get("languageTurCount"));
    }
}
