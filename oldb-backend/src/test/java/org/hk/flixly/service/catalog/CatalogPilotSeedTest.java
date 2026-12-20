package org.hk.flixly.service.catalog;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.hk.flixly.repository.AuthorRepository;
import org.hk.flixly.repository.BookRepository;
import org.hk.flixly.repository.CatalogImportRunRepository;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;

class CatalogPilotSeedTest {

    private CatalogPilotImportService service() {
        return new CatalogPilotImportService(
                new ObjectMapper(),
                mock(CatalogMatchService.class),
                mock(CatalogMergeService.class),
                mock(CatalogImportRunRepository.class),
                mock(BookRepository.class),
                mock(AuthorRepository.class),
                mock(CatalogIdentifierService.class),
                new CatalogFieldGuard()
        );
    }

    @Test
    void seedCoversTargetCategoriesAndNewAuthors() {
        List<CatalogPilotImportService.SeedItem> seed = service().loadSeed();
        assertTrue(seed.size() >= 50 && seed.size() <= 100, "seed size=" + seed.size());

        Set<String> categories = new HashSet<>();
        Set<String> authors = new HashSet<>();
        int verifiedExternal = 0;
        for (CatalogPilotImportService.SeedItem item : seed) {
            categories.add(item.category());
            authors.add(item.authorName());
            assertEquals("tur", item.catalogLanguage());
            assertTrue(item.originalLanguage() != null && !item.originalLanguage().isBlank());
            assertNull(item.coverUrl(), "cover must not be invented in seed load");
            if ("open_library".equals(item.metadataSource())) {
                verifiedExternal++;
                assertTrue(item.isbn() != null || item.openLibraryKey() != null);
            } else {
                assertNull(item.isbn(), "unverified ISBN must be stripped");
            }
        }
        assertTrue(verifiedExternal >= 3, "expected OL-verified edition ids");
        assertTrue(categories.contains("turk_edebiyati"));
        assertTrue(categories.contains("dunya_edebiyati"));
        assertTrue(categories.contains("guncel_roman"));
        assertTrue(categories.contains("felsefe"));
        assertTrue(categories.contains("tarih"));
        assertTrue(categories.contains("fantastik"));
        assertTrue(authors.contains("Oğuz Atay"));
        assertTrue(authors.contains("J. R. R. Tolkien"));
        assertTrue(authors.contains("Yuval Noah Harari"));
        assertTrue(authors.size() > 22, "pilot should introduce authors beyond current 22");
    }

    @Test
    void applyRemainsBlockedByDefault() {
        CatalogPilotImportService svc = service();
        assertThrows(IllegalStateException.class, () -> svc.apply("tester"));
    }
}
