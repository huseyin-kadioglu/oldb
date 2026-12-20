package org.hk.flixly.service.catalog;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIf;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Offline dry-run against a TSV snapshot of the live catalog (no writes).
 * Enabled when target/books-snapshot.tsv exists.
 */
class CatalogPilotOfflineDryRunTest {

    static boolean snapshotExists() {
        return Files.isRegularFile(Path.of("target/books-snapshot.tsv"));
    }

    @Test
    @EnabledIf("snapshotExists")
    void previewAgainstLiveSnapshot() throws Exception {
        CatalogPilotImportService service = new CatalogPilotImportService(
                new ObjectMapper(), null, null, null, null, null, null, new CatalogFieldGuard());
        List<CatalogPilotImportService.SeedItem> seed = service.loadSeed();

        List<Snap> snaps = new ArrayList<>();
        for (String line : Files.readAllLines(Path.of("target/books-snapshot.tsv"))) {
            if (line.isBlank()) continue;
            String[] p = line.split("\t", -1);
            if (p.length < 6) continue;
            snaps.add(new Snap(p[0], p[1], p[2], p[3], p[4], Long.parseLong(p[5].trim())));
        }
        assertTrue(snaps.size() >= 200);

        Set<Long> userLinked = Set.of(
                1L, 2L, 4L, 5L, 7L, 10L, 11L, 12L, 18L, 19L, 20L, 21L, 22L, 23L, 24L, 25L,
                30L, 31L, 32L, 33L, 34L, 35L, 36L, 37L, 38L, 40L, 58L, 59L, 62L, 66L, 71L,
                74L, 75L, 82L, 154L, 171L, 179L, 186L, 216L, 222L);

        int createdNew = 0, matched = 0, wouldUpdate = 0, ambiguous = 0, invalid = 0;
        int userLinkedHits = 0;
        Map<String, Integer> byDisposition = new HashMap<>();

        for (CatalogPilotImportService.SeedItem item : seed) {
            if (item.title() == null || item.authorName() == null) {
                invalid++;
                continue;
            }
            List<Snap> hits = new ArrayList<>();
            String ol = item.openLibraryKey() == null ? "" : CatalogIdentifierService.normalizeOlWork(item.openLibraryKey());
            String isbn = item.isbn() == null ? "" : item.isbn().replaceAll("[^0-9Xx]", "");
            for (Snap s : snaps) {
                if (!ol.isBlank() && ol.equals(CatalogIdentifierService.normalizeOlWork(s.olKey()))) {
                    hits.add(s);
                    continue;
                }
                if (!isbn.isBlank() && !s.isbn().isBlank()
                        && isbn.equals(s.isbn().replaceAll("[^0-9Xx]", ""))) {
                    hits.add(s);
                    continue;
                }
                boolean authorOk = CatalogFieldGuard.sameText(item.authorName(), s.author());
                boolean titleOk = CatalogFieldGuard.sameText(item.title(), s.title())
                        || CatalogFieldGuard.sameText(item.originalTitle(), s.originalTitle())
                        || CatalogFieldGuard.sameText(item.title(), s.originalTitle())
                        || CatalogFieldGuard.sameText(item.originalTitle(), s.title());
                if (authorOk && titleOk) {
                    hits.add(s);
                }
            }
            // dedupe
            Map<Long, Snap> uniq = new HashMap<>();
            for (Snap h : hits) uniq.put(h.id(), h);
            hits = new ArrayList<>(uniq.values());

            String disposition;
            if (hits.isEmpty()) {
                disposition = "NEW";
                createdNew++;
            } else if (hits.size() > 1) {
                disposition = "AMBIGUOUS";
                ambiguous++;
            } else {
                Snap hit = hits.get(0);
                boolean linked = userLinked.contains(hit.id());
                if (linked) userLinkedHits++;
                boolean needs = (hit.isbn().isBlank() && item.isbn() != null && !item.isbn().isBlank())
                        || (hit.olKey().isBlank() && item.openLibraryKey() != null && !item.openLibraryKey().isBlank());
                if (needs) {
                    disposition = "UPDATE";
                    wouldUpdate++;
                } else {
                    disposition = "MATCHED";
                    matched++;
                }
            }
            byDisposition.merge(disposition, 1, Integer::sum);
        }

        System.out.printf(Locale.ROOT,
                "PILOT_DRY_RUN seed=%d NEW=%d MATCHED=%d UPDATE=%d AMBIGUOUS=%d INVALID=%d userLinkedHits=%d%n",
                seed.size(), createdNew, matched, wouldUpdate, ambiguous, invalid, userLinkedHits);
        System.out.println("byDisposition=" + byDisposition);

        assertTrue(createdNew > 20, "pilot should mostly add new works, new=" + createdNew);
        assertTrue(matched + wouldUpdate > 0, "some classics should match existing catalog");
        Files.writeString(Path.of("target/pilot-dry-run-summary.txt"),
                "seed=" + seed.size()
                        + " NEW=" + createdNew
                        + " MATCHED=" + matched
                        + " UPDATE=" + wouldUpdate
                        + " AMBIGUOUS=" + ambiguous
                        + " INVALID=" + invalid
                        + " userLinkedHits=" + userLinkedHits
                        + "\n");
    }

    private record Snap(String title, String author, String originalTitle, String isbn, String olKey, long id) {}
}
