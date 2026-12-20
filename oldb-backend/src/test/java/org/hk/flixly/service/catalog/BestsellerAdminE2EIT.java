package org.hk.flixly.service.catalog;

import org.hk.flixly.model.BestsellerListDto;
import org.hk.flixly.model.BestsellerListItemDto;
import org.hk.flixly.model.RankedShelfDto;
import org.hk.flixly.model.enums.BestsellerListStatus;
import org.hk.flixly.model.enums.BestsellerListType;
import org.hk.flixly.repository.BookRepository;
import org.hk.flixly.service.BestsellerListService;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.MethodOrderer;
import org.junit.jupiter.api.Order;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestMethodOrder;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.TestPropertySource;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * End-to-end bestseller list curation against live catalog DB.
 * Enable: -Dbestseller.e2e=true
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@TestPropertySource(properties = {
        "catalog.openlibrary.import-on-empty=false",
        "spring.flyway.enabled=false",
        "spring.jpa.hibernate.ddl-auto=update"
})
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
class BestsellerAdminE2EIT {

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
    BestsellerListService bestsellerListService;
    @Autowired
    BookRepository bookRepository;

    private static Long listId;

    @Test
    @Order(1)
    void createPublishAndExposeWeeklyShelf() {
        Assumptions.assumeTrue("true".equalsIgnoreCase(System.getProperty("bestseller.e2e")));

        // Prefer catalog hits from Kitapyurdu 2024 year list / D&R public titles (manual curation, no scrape).
        String[] preferred = {
                "Algernon'a Çiçekler",
                "Gece Yarısı Kütüphanesi",
                "Küçük Prens",
                "Kuyucaklı Yusuf",
                "İnsan Neyle Yaşar",
                "1984",
                "Simyacı",
                "Sapiens",
                "Dune",
                "Tutunamayanlar"
        };
        List<BestsellerListItemDto> items = new ArrayList<>();
        int rank = 1;
        for (String title : preferred) {
            var hits = bookRepository.findAll().stream()
                    .filter(b -> title.equalsIgnoreCase(b.getTitle())
                            || (b.getOriginalTitle() != null && title.equalsIgnoreCase(b.getOriginalTitle())))
                    .toList();
            if (hits.isEmpty()) continue;
            items.add(BestsellerListItemDto.builder()
                    .bookId(hits.get(0).getId())
                    .rank(rank++)
                    .build());
            if (items.size() >= 8) break;
        }
        assertTrue(items.size() >= 5, "need enough catalog hits for weekly list, got=" + items.size());

        BestsellerListDto created = bestsellerListService.create(BestsellerListDto.builder()
                .listType(BestsellerListType.WEEKLY)
                .title("Haftanın çok satanları")
                .sourceName("Kitapyurdu / D&R (manuel seçim)")
                .sourceUrl("https://www.kitapyurdu.com/index.php?list_id=1814&route=product/list")
                .periodStart(LocalDate.now().minusDays(6))
                .periodEnd(LocalDate.now())
                .items(items)
                .build(), "e2e-admin");
        listId = created.getId();
        assertEquals(BestsellerListStatus.DRAFT, created.getStatus());

        BestsellerListDto published = bestsellerListService.publish(listId, "e2e-admin");
        assertEquals(BestsellerListStatus.PUBLISHED, published.getStatus());
        assertTrue(published.getMissingBookIds() == null || published.getMissingBookIds().isEmpty());

        RankedShelfDto shelf = bestsellerListService.publishedShelf(BestsellerListType.WEEKLY);
        assertNotNull(shelf);
        assertFalse(shelf.getItems().isEmpty());
        assertEquals(items.size(), shelf.getItems().size());
        assertEquals(1, shelf.getItems().get(0).getRank());
    }

    @Test
    @Order(2)
    void missingBooksReportForUnknownIds() {
        Assumptions.assumeTrue("true".equalsIgnoreCase(System.getProperty("bestseller.e2e")));
        Assumptions.assumeTrue(listId != null);

        // Add a phantom book id via replace (allowed in draft items, reported as missing)
        BestsellerListDto current = bestsellerListService.get(listId);
        List<BestsellerListItemDto> withGhost = new ArrayList<>(current.getItems());
        withGhost.add(BestsellerListItemDto.builder().bookId(9_999_999L).rank(90).build());
        // Must unpublish/edit as draft first? replaceItems works on any status
        bestsellerListService.unpublish(listId, "e2e-admin");
        bestsellerListService.replaceItems(listId, withGhost, "e2e-admin");
        Map<String, Object> report = bestsellerListService.missingBooksReport(listId);
        @SuppressWarnings("unchecked")
        List<Long> missing = (List<Long>) report.get("missingBookIds");
        assertTrue(missing.contains(9_999_999L));

        // Restore clean published list without ghost
        List<BestsellerListItemDto> clean = withGhost.stream()
                .filter(i -> i.getBookId() != 9_999_999L)
                .toList();
        bestsellerListService.replaceItems(listId, clean, "e2e-admin");
        bestsellerListService.publish(listId, "e2e-admin");
    }
}
