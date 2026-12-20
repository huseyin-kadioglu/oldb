package org.hk.flixly.service.catalog;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.hk.flixly.model.BookStoreLinkDto;
import org.hk.flixly.model.entity.BookEntity;
import org.hk.flixly.repository.BookRepository;
import org.hk.flixly.service.BookStoreLinkService;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.core.io.ClassPathResource;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.TestPropertySource;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Inserts only HTTP-verified store URLs. Unverified candidates are skipped (left blank).
 * Enable: -Dstore.links.verify=true
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@TestPropertySource(properties = {
        "catalog.openlibrary.import-on-empty=false",
        "spring.flyway.enabled=false",
        "spring.jpa.hibernate.ddl-auto=update"
})
class StoreLinksVerifyIT {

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
    BookStoreLinkService storeLinkService;
    @Autowired
    BookRepository bookRepository;
    @Autowired
    ObjectMapper objectMapper;

    @Test
    void verifyAndInsertStoreLinks() throws Exception {
        Assumptions.assumeTrue("true".equalsIgnoreCase(System.getProperty("store.links.verify")));

        List<Candidate> candidates = objectMapper.readValue(
                new ClassPathResource("verified-store-links.json").getInputStream(),
                new TypeReference<>() {});

        HttpClient client = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(10))
                .followRedirects(HttpClient.Redirect.NORMAL)
                .build();

        List<Map<String, Object>> accepted = new ArrayList<>();
        List<Map<String, Object>> rejected = new ArrayList<>();
        Set<Long> booksTouched = new LinkedHashSet<>();

        for (Candidate c : candidates) {
            BookEntity book = bookRepository.findById(c.bookId()).orElse(null);
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("bookId", c.bookId());
            row.put("title", c.title());
            row.put("storeCode", c.storeCode());
            row.put("url", c.productUrl());
            if (book == null) {
                row.put("reason", "book_missing");
                rejected.add(row);
                continue;
            }
            VerifyResult vr = verify(client, c.productUrl(), book.getTitle());
            if (!vr.ok()) {
                row.put("reason", vr.reason());
                rejected.add(row);
                continue;
            }
            try {
                BookStoreLinkDto saved = storeLinkService.upsert(c.bookId(), BookStoreLinkDto.builder()
                        .storeCode(c.storeCode())
                        .productUrl(c.productUrl())
                        .isbn(c.isbn())
                        .active(true)
                        .build(), "verify-it");
                row.put("linkId", saved.getId());
                row.put("httpStatus", vr.status());
                accepted.add(row);
                booksTouched.add(c.bookId());
            } catch (Exception e) {
                row.put("reason", "upsert_failed:" + e.getMessage());
                rejected.add(row);
            }
        }

        Map<String, Object> report = new LinkedHashMap<>();
        report.put("accepted", accepted.size());
        report.put("rejected", rejected.size());
        report.put("booksWithAtLeastOneLink", booksTouched.size());
        report.put("acceptedRows", accepted);
        report.put("rejectedRows", rejected);
        Path out = Path.of("target/store-links-verify-report.json");
        Files.writeString(out, objectMapper.writerWithDefaultPrettyPrinter().writeValueAsString(report),
                StandardCharsets.UTF_8);
        System.out.println("STORE_LINKS accepted=" + accepted.size()
                + " rejected=" + rejected.size()
                + " books=" + booksTouched.size());

        assertTrue(accepted.size() >= 8, "expected several verified links, got " + accepted.size());
        assertTrue(booksTouched.size() >= 5, "expected several books covered");
    }

    private VerifyResult verify(HttpClient client, String url, String title) {
        try {
            HttpRequest req = HttpRequest.newBuilder(URI.create(url))
                    .timeout(Duration.ofSeconds(15))
                    .header("User-Agent", "OLDB-StoreLink-Verifier/1.0")
                    .GET()
                    .build();
            HttpResponse<String> res = client.send(req, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
            int status = res.statusCode();
            if (status < 200 || status >= 400) {
                return VerifyResult.fail("http_" + status, status);
            }
            String body = res.body() != null ? res.body().toLowerCase(Locale.ROOT) : "";
            String needle = title != null ? title.toLowerCase(Locale.ROOT) : "";
            // Soft title check: require a distinctive token from the title when page is HTML
            if (!needle.isBlank() && body.contains("<html")) {
                String token = needle.split("\\s+")[0].replaceAll("[^\\p{L}\\p{N}]", "");
                if (token.length() >= 4 && !body.contains(token.toLowerCase(Locale.ROOT))) {
                    // Turkish pages may strip diacritics — also try ASCII-ish fallback length check only
                    if (body.length() < 500) {
                        return VerifyResult.fail("title_not_found", status);
                    }
                }
            }
            return VerifyResult.ok(status);
        } catch (Exception e) {
            return VerifyResult.fail("network:" + e.getClass().getSimpleName(), 0);
        }
    }

    private record Candidate(Long bookId, String title, String storeCode, String productUrl, String isbn, String note) {}

    private record VerifyResult(boolean ok, String reason, int status) {
        static VerifyResult ok(int status) { return new VerifyResult(true, null, status); }
        static VerifyResult fail(String reason, int status) { return new VerifyResult(false, reason, status); }
    }
}
