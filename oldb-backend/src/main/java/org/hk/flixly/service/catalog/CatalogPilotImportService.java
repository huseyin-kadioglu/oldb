package org.hk.flixly.service.catalog;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.hk.flixly.model.CatalogPilotImportReportDto;
import org.hk.flixly.model.entity.AuthorEntity;
import org.hk.flixly.model.entity.BookEntity;
import org.hk.flixly.model.entity.CatalogImportRunEntity;
import org.hk.flixly.model.enums.CatalogMatchConfidence;
import org.hk.flixly.repository.AuthorRepository;
import org.hk.flixly.repository.BookRepository;
import org.hk.flixly.repository.CatalogImportRunRepository;
import org.hk.flixly.service.CatalogGenreCatalog;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.io.InputStream;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;

@Service
public class CatalogPilotImportService {

    private static final Logger log = LoggerFactory.getLogger(CatalogPilotImportService.class);

    public static final String SEED_RESOURCE = "catalog/pilot-seed-tr.json";
    public static final String SOURCE_PILOT = "PILOT_SEED";
    public static final int EXPECTED_NEW = 52;
    public static final int EXPECTED_MATCHED_BUCKET = 23; // MATCHED + UPDATE combined from prior offline dry-run

    private final ObjectMapper objectMapper;
    private final CatalogMatchService matchService;
    private final CatalogMergeService mergeService;
    private final CatalogImportRunRepository importRunRepository;
    private final BookRepository bookRepository;
    private final AuthorRepository authorRepository;
    private final CatalogIdentifierService identifierService;
    private final CatalogFieldGuard fieldGuard;

    private final AtomicBoolean applyLatchConsumed = new AtomicBoolean(false);

    @Value("${catalog.pilot.apply-enabled:false}")
    private boolean applyEnabled;

    @Value("${catalog.pilot.apply-new-only:true}")
    private boolean applyNewOnly;

    @Value("${catalog.pilot.expect-new:" + EXPECTED_NEW + "}")
    private int expectNew;

    @Value("${catalog.pilot.expect-matched-bucket:" + EXPECTED_MATCHED_BUCKET + "}")
    private int expectMatchedBucket;

    @Value("${catalog.pilot.abort-on-count-mismatch:true}")
    private boolean abortOnCountMismatch;

    public CatalogPilotImportService(
            ObjectMapper objectMapper,
            CatalogMatchService matchService,
            CatalogMergeService mergeService,
            CatalogImportRunRepository importRunRepository,
            BookRepository bookRepository,
            AuthorRepository authorRepository,
            CatalogIdentifierService identifierService,
            CatalogFieldGuard fieldGuard) {
        this.objectMapper = objectMapper;
        this.matchService = matchService;
        this.mergeService = mergeService;
        this.importRunRepository = importRunRepository;
        this.bookRepository = bookRepository;
        this.authorRepository = authorRepository;
        this.identifierService = identifierService;
        this.fieldGuard = fieldGuard;
    }

    public List<SeedItem> loadSeed() {
        try (InputStream in = new ClassPathResource(SEED_RESOURCE).getInputStream()) {
            List<SeedItem> raw = objectMapper.readValue(in, new TypeReference<>() {});
            List<SeedItem> sanitized = new ArrayList<>(raw.size());
            for (SeedItem item : raw) {
                sanitized.add(sanitizeSeedItem(item));
            }
            return sanitized;
        } catch (Exception e) {
            throw new IllegalStateException("Pilot seed okunamadı: " + e.getMessage(), e);
        }
    }

    /**
     * Drop inventable / unverified edition fields. ISBN and OL keys are kept only when
     * the seed marks {@code metadataSource=open_library} (verified against OL before ship).
     * Cover and pageCount are never invented from seed.
     */
    static SeedItem sanitizeSeedItem(SeedItem item) {
        if (item == null) {
            return null;
        }
        boolean verifiedExternal = item.metadataSource() != null
                && "open_library".equalsIgnoreCase(item.metadataSource().trim());
        String isbn = verifiedExternal ? blankToNull(item.isbn()) : null;
        String ol = verifiedExternal ? blankToNull(item.openLibraryKey()) : null;
        // Never carry cover/pageCount from seed JSON even if present later
        return new SeedItem(
                blankToNull(item.title()),
                blankToNull(item.originalTitle()),
                blankToNull(item.authorName()),
                blankToNull(item.catalogLanguage()),
                blankToNull(item.originalLanguage()),
                blankToNull(item.genres()),
                blankToNull(item.category()),
                item.year(),
                isbn,
                ol,
                verifiedExternal ? "open_library" : "pilot_curated",
                null
        );
    }

    @Transactional
    public CatalogPilotImportReportDto dryRun(String actor) {
        return run("DRY_RUN", actor, false);
    }

    /**
     * Controlled NEW-only apply. Requires {@code catalog.pilot.apply-enabled=true},
     * admin/staff caller (enforced at controller), and a one-shot latch per JVM.
     * After success the latch stays consumed so APPLY stays closed until process restart
     * with the flag explicitly enabled again (default remains false in properties).
     */
    @Transactional
    public CatalogPilotImportReportDto apply(String actor) {
        if (!applyEnabled) {
            throw new IllegalStateException(
                    "Pilot APPLY kapalı (catalog.pilot.apply-enabled=false).");
        }
        if (!applyLatchConsumed.compareAndSet(false, true)) {
            throw new IllegalStateException(
                    "Pilot APPLY bu süreçte zaten kullanıldı; varsayılan olarak kapalı.");
        }
        try {
            CatalogPilotImportReportDto preview = classifyOnly();
            assertExpectedCounts(preview);
            return run("APPLY", actor, true);
        } catch (RuntimeException e) {
            // Allow a retry in the same JVM only if the write did not complete.
            applyLatchConsumed.set(false);
            throw e;
        }
    }

    /** Kept for tests / legacy controller mapping while APPLY is gated. */
    @Transactional
    public CatalogPilotImportReportDto applyBlocked(String actor) {
        return apply(actor);
    }

    public boolean isApplyEnabled() {
        return applyEnabled && !applyLatchConsumed.get();
    }

    private void assertExpectedCounts(CatalogPilotImportReportDto preview) {
        if (!abortOnCountMismatch) {
            return;
        }
        int matchedBucket = preview.getMatched() + preview.getWouldUpdate();
        if (preview.getCreatedNew() != expectNew || matchedBucket != expectMatchedBucket) {
            throw new IllegalStateException(String.format(
                    "Dry-run sayıları beklenenden farklı — APPLY iptal. NEW=%d (beklenen %d), MATCHED+UPDATE=%d (beklenen %d), AMBIGUOUS=%d, INVALID=%d",
                    preview.getCreatedNew(), expectNew,
                    matchedBucket, expectMatchedBucket,
                    preview.getAmbiguous(), preview.getInvalid()));
        }
        if (preview.getAmbiguous() != 0 || preview.getInvalid() != 0) {
            throw new IllegalStateException(
                    "APPLY iptal: AMBIGUOUS veya INVALID satır var. Önce admin incelemesi gerekli.");
        }
    }

    private CatalogPilotImportReportDto classifyOnly() {
        return buildReport("PRECHECK", null, false, false);
    }

    private CatalogPilotImportReportDto run(String mode, String actor, boolean apply) {
        return buildReport(mode, actor, apply, true);
    }

    private CatalogPilotImportReportDto buildReport(
            String mode, String actor, boolean apply, boolean persistRun) {
        List<SeedItem> seed = loadSeed();
        Set<Long> userLinked = loadUserLinkedBookIds();

        int createdNew = 0;
        int matched = 0;
        int wouldUpdate = 0;
        int ambiguous = 0;
        int invalid = 0;
        int authorsCreated = 0;
        Map<String, Integer> byCategory = new LinkedHashMap<>();
        List<CatalogPilotImportReportDto.Row> rows = new ArrayList<>();

        for (SeedItem item : seed) {
            byCategory.merge(item.category() != null ? item.category() : "other", 1, Integer::sum);

            List<String> isbns = new ArrayList<>();
            if (item.isbn() != null && !item.isbn().isBlank()) {
                isbns.add(item.isbn());
            }
            CatalogMatchService.MatchResult result = matchService.match(new CatalogMatchService.Candidate(
                    item.title(),
                    item.originalTitle(),
                    item.authorName(),
                    isbns,
                    item.openLibraryKey(),
                    item.year()
            ));

            if (result.invalid()) {
                invalid++;
                rows.add(row(item, "INVALID", null, result.invalidMessage(), null, false, List.of(),
                        result.invalidMessage()));
                continue;
            }

            if (CatalogMatchConfidence.AMBIGUOUS.equals(result.confidence())) {
                ambiguous++;
                List<Long> ids = result.candidates().stream().map(BookEntity::getId).toList();
                if (apply) {
                    // Never auto-merge; queue for admin.
                    if (ids.size() >= 2) {
                        Long target = ids.get(0);
                        for (int i = 1; i < ids.size(); i++) {
                            mergeService.propose(ids.get(i), target, result.reason(),
                                    CatalogMatchConfidence.AMBIGUOUS, "pilot:" + item.title());
                        }
                    }
                }
                rows.add(row(item, "AMBIGUOUS", result.confidence(), result.reason(), null,
                        ids.stream().anyMatch(userLinked::contains), ids, "Admin onayı gerekli"));
                continue;
            }

            if (CatalogMatchConfidence.NONE.equals(result.confidence()) || result.book() == null) {
                Long newId = null;
                String note = "Yeni yazar/kitap adayı — APPLY sonrası eklenecek";
                if (apply && applyNewOnly) {
                    AuthorResolve authorResolve = findOrCreateAuthor(item.authorName());
                    if (authorResolve.created()) {
                        authorsCreated++;
                    }
                    BookEntity created = createPilotBook(item, authorResolve.author(), actor);
                    newId = created.getId();
                    note = "Yeni kayıt oluşturuldu";
                }
                createdNew++;
                rows.add(row(item, "NEW", CatalogMatchConfidence.NONE, "none", newId, false, List.of(), note));
                continue;
            }

            BookEntity book = result.book();
            boolean linked = userLinked.contains(book.getId());
            // MATCHED / UPDATE: never mutate existing books in this pilot phase
            boolean updateNeeded = wouldUpdate(book, item);
            if (updateNeeded) {
                wouldUpdate++;
                rows.add(row(item, "UPDATE", result.confidence(), result.reason(), book.getId(), linked, List.of(),
                        apply
                                ? "Pilot APPLY NEW-only — mevcut kayıt güncellenmedi"
                                : (linked
                                ? "Kullanıcı verisi korunacak; bu aşamada güncellenmeyecek"
                                : "Boş alan doldurma adayı — bu aşamada güncellenmeyecek")));
            } else {
                matched++;
                rows.add(row(item, "MATCHED", result.confidence(), result.reason(), book.getId(), linked, List.of(),
                        apply ? "Mevcut kayıt korundu" : "Değişiklik yok / kilitli"));
            }
        }

        CatalogPilotImportReportDto report = CatalogPilotImportReportDto.builder()
                .mode(mode)
                .status("COMPLETED")
                .seedSize(seed.size())
                .createdNew(createdNew)
                .matched(matched)
                .wouldUpdate(wouldUpdate)
                .ambiguous(ambiguous)
                .invalid(invalid)
                .authorsCreated(authorsCreated)
                .protectedUserLinkedBooks(userLinked.size())
                .byCategory(byCategory)
                .rows(rows)
                .build();

        if (persistRun) {
            try {
                CatalogImportRunEntity run = importRunRepository.save(CatalogImportRunEntity.builder()
                        .mode(mode)
                        .status("COMPLETED")
                        .source(SOURCE_PILOT)
                        .createdNew(createdNew)
                        .matched(matched)
                        .wouldUpdate(wouldUpdate)
                        .ambiguous(ambiguous)
                        .invalidCount(invalid)
                        .reportJson(objectMapper.writeValueAsString(report))
                        .createdBy(actor)
                        .build());
                report.setRunId(run.getId());
            } catch (Exception e) {
                throw new IllegalStateException("Import run kaydı yazılamadı: " + e.getMessage(), e);
            }
        }

        if (apply) {
            log.info("Pilot APPLY tamamlandı NEW={} authorsCreated={} actor={}", createdNew, authorsCreated, actor);
        }
        return report;
    }

    private AuthorResolve findOrCreateAuthor(String name) {
        String trimmed = name.trim();
        return authorRepository.findByName(trimmed)
                .map(a -> new AuthorResolve(a, false))
                .orElseGet(() -> {
                    AuthorEntity created = authorRepository.save(AuthorEntity.builder()
                            .name(trimmed)
                            .source(SOURCE_PILOT)
                            .wonNobelPrize(false)
                            .build());
                    return new AuthorResolve(created, true);
                });
    }

    private BookEntity createPilotBook(SeedItem item, AuthorEntity author, String actor) {
        BookEntity book = new BookEntity();
        book.setTitle(item.title().trim());
        book.setOriginalTitle(blankToNull(item.originalTitle()));
        book.setAuthorId(author.getId());
        book.setPublicationYear(item.year() != null ? item.year() : 0);
        book.setLanguage(blankToNull(item.catalogLanguage()));
        book.setOriginalLanguage(blankToNull(item.originalLanguage()));
        book.setGenres(CatalogGenreCatalog.canonicalizeCsv(item.genres()));
        book.setIsbn(blankToNull(item.isbn()));
        book.setOpenLibraryKey(blankToNull(
                item.openLibraryKey() != null
                        ? CatalogIdentifierService.normalizeOlWork(item.openLibraryKey())
                        : null));
        book.setCoverUrl(null); // never invent
        book.setPageCount(null);
        book.setSource(SOURCE_PILOT);
        book.setSourceRef(item.metadataSource());
        book.setCreatedBy(actor);
        book.setUpdatedBy(actor);
        book.setEditorChoice(false);
        book.setWeeklyPick(false);
        book.setNewRelease(false);
        BookEntity saved = bookRepository.save(book);
        identifierService.syncFromBook(saved);
        return saved;
    }

    private boolean wouldUpdate(BookEntity book, SeedItem item) {
        if (fieldGuard.canImportFill(book, CatalogFieldGuard.ISBN, book.getIsbn())
                && item.isbn() != null && !item.isbn().isBlank()
                && (book.getIsbn() == null || book.getIsbn().isBlank())) {
            return true;
        }
        if (fieldGuard.canImportFill(book, CatalogFieldGuard.OPEN_LIBRARY_KEY, book.getOpenLibraryKey())
                && item.openLibraryKey() != null && !item.openLibraryKey().isBlank()
                && (book.getOpenLibraryKey() == null || book.getOpenLibraryKey().isBlank())) {
            return true;
        }
        if (fieldGuard.canImportFill(book, CatalogFieldGuard.ORIGINAL_LANGUAGE, book.getOriginalLanguage())
                && item.originalLanguage() != null
                && (book.getOriginalLanguage() == null || book.getOriginalLanguage().isBlank())) {
            return true;
        }
        if (fieldGuard.canImportFill(book, CatalogFieldGuard.LANGUAGE, book.getLanguage())
                && item.catalogLanguage() != null
                && (book.getLanguage() == null || book.getLanguage().isBlank())) {
            return true;
        }
        if (fieldGuard.canImportFill(book, CatalogFieldGuard.GENRES, book.getGenres())
                && item.genres() != null
                && (book.getGenres() == null || book.getGenres().isBlank())) {
            return true;
        }
        return false;
    }

    private Set<Long> loadUserLinkedBookIds() {
        Set<Long> ids = new LinkedHashSet<>();
        try {
            @SuppressWarnings("unchecked")
            List<Number> rows = bookRepository.findUserLinkedBookIds();
            for (Number n : rows) {
                if (n != null) {
                    ids.add(n.longValue());
                }
            }
        } catch (Exception ignored) {
            // Fallback empty in exotic test DBs
        }
        return ids;
    }

    private static CatalogPilotImportReportDto.Row row(
            SeedItem item,
            String disposition,
            String confidence,
            String reason,
            Long matchedId,
            boolean userLinked,
            List<Long> ambiguousIds,
            String note) {
        return CatalogPilotImportReportDto.Row.builder()
                .title(item.title())
                .authorName(item.authorName())
                .category(item.category())
                .disposition(disposition)
                .confidence(confidence)
                .reason(reason)
                .matchedBookId(matchedId)
                .userLinked(userLinked)
                .ambiguousBookIds(ambiguousIds)
                .note(note)
                .build();
    }

    private static String blankToNull(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        return value.trim();
    }

    private record AuthorResolve(AuthorEntity author, boolean created) {}

    public record SeedItem(
            String title,
            String originalTitle,
            String authorName,
            String catalogLanguage,
            String originalLanguage,
            String genres,
            String category,
            Integer year,
            String isbn,
            String openLibraryKey,
            String metadataSource,
            String coverUrl
    ) {}
}
