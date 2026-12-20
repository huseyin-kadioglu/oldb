package org.hk.flixly.controller;

import org.hk.flixly.model.AuthorApprovalDto;
import org.hk.flixly.model.BestsellerListDto;
import org.hk.flixly.model.BestsellerListItemDto;
import org.hk.flixly.model.BookApprovalDto;
import org.hk.flixly.model.BookStoreLinkDto;
import org.hk.flixly.model.CatalogBookDto;
import org.hk.flixly.model.CatalogDuplicateCheckDto;
import org.hk.flixly.model.CatalogPilotImportReportDto;
import org.hk.flixly.model.IsbnLookupDto;
import org.hk.flixly.model.UserEntity;
import org.hk.flixly.model.entity.AuthorEntity;
import org.hk.flixly.model.entity.BookIdentifierEntity;
import org.hk.flixly.model.entity.CatalogMergeProposalEntity;
import org.hk.flixly.model.enums.UserRole;
import org.hk.flixly.service.AuthorService;
import org.hk.flixly.service.BestsellerListService;
import org.hk.flixly.service.BookService;
import org.hk.flixly.service.BookStoreLinkService;
import org.hk.flixly.service.CatalogGenreCatalog;
import org.hk.flixly.service.OpenLibraryImportService;
import org.hk.flixly.service.catalog.CatalogIdentifierService;
import org.hk.flixly.service.catalog.CatalogLanguageAuditService;
import org.hk.flixly.service.catalog.CatalogMergeService;
import org.hk.flixly.service.catalog.CatalogPilotImportService;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.web.bind.annotation.*;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Admin / moderatör katalog editörü. Community katkı akışının aksine
 * onay kuyruğu yoktur; kayıtlar doğrudan canlı katalog tablolarına yazılır.
 */
@CrossOrigin
@RestController
@RequestMapping("/admin/catalog")
@PreAuthorize("hasAnyRole('ADMIN','MODERATOR')")
public class CatalogEditorController {

    private final AuthorService authorService;
    private final BookService bookService;
    private final OpenLibraryImportService openLibraryImportService;
    private final CatalogPilotImportService pilotImportService;
    private final CatalogMergeService mergeService;
    private final CatalogIdentifierService identifierService;
    private final CatalogLanguageAuditService languageAuditService;
    private final BestsellerListService bestsellerListService;
    private final BookStoreLinkService bookStoreLinkService;

    public CatalogEditorController(
            AuthorService authorService,
            BookService bookService,
            OpenLibraryImportService openLibraryImportService,
            CatalogPilotImportService pilotImportService,
            CatalogMergeService mergeService,
            CatalogIdentifierService identifierService,
            CatalogLanguageAuditService languageAuditService,
            BestsellerListService bestsellerListService,
            BookStoreLinkService bookStoreLinkService
    ) {
        this.authorService = authorService;
        this.bookService = bookService;
        this.openLibraryImportService = openLibraryImportService;
        this.pilotImportService = pilotImportService;
        this.mergeService = mergeService;
        this.identifierService = identifierService;
        this.languageAuditService = languageAuditService;
        this.bestsellerListService = bestsellerListService;
        this.bookStoreLinkService = bookStoreLinkService;
    }

    private boolean isStaff(UserDetails userDetails) {
        return userDetails instanceof UserEntity actor && UserRole.isStaff(actor.getRole());
    }

    private String actorName(UserDetails userDetails) {
        if (userDetails instanceof UserEntity u) {
            if (u.getUsername() != null && !u.getUsername().isBlank()) return u.getUsername();
            return u.getEmail();
        }
        return userDetails != null ? userDetails.getUsername() : null;
    }

    private ResponseEntity<?> forbidden() {
        return ResponseEntity.status(403).body(Map.of("message", "Bu işlem için yetkiniz yok."));
    }

    @PostMapping("/authors")
    public ResponseEntity<?> createAuthor(
            @AuthenticationPrincipal UserDetails userDetails,
            @RequestBody AuthorApprovalDto dto
    ) {
        if (!isStaff(userDetails)) return forbidden();
        try {
            AuthorEntity saved = authorService.createAuthorDirect(dto);
            return ResponseEntity.ok(saved);
        } catch (IllegalArgumentException | IllegalStateException e) {
            return ResponseEntity.badRequest().body(Map.of("message", e.getMessage()));
        }
    }

    @GetMapping("/authors/{id}")
    public ResponseEntity<?> getAuthor(
            @AuthenticationPrincipal UserDetails userDetails,
            @PathVariable Long id
    ) {
        if (!isStaff(userDetails)) return forbidden();
        try {
            return ResponseEntity.ok(authorService.getAuthorEntity(id));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.status(404).body(Map.of("message", e.getMessage()));
        }
    }

    @PutMapping("/authors/{id}")
    public ResponseEntity<?> updateAuthor(
            @AuthenticationPrincipal UserDetails userDetails,
            @PathVariable Long id,
            @RequestBody AuthorApprovalDto dto
    ) {
        if (!isStaff(userDetails)) return forbidden();
        try {
            AuthorEntity saved = authorService.updateAuthorDirect(id, dto);
            return ResponseEntity.ok(saved);
        } catch (IllegalArgumentException | IllegalStateException e) {
            return ResponseEntity.badRequest().body(Map.of("message", e.getMessage()));
        }
    }

    @PostMapping("/books")
    public ResponseEntity<?> createBook(
            @AuthenticationPrincipal UserDetails userDetails,
            @RequestBody BookApprovalDto dto
    ) {
        if (!isStaff(userDetails)) return forbidden();
        try {
            CatalogBookDto saved = bookService.createBookDirect(dto, actorName(userDetails));
            return ResponseEntity.ok(saved);
        } catch (BookService.WeeklyPickConflictException e) {
            return weeklyConflict(e);
        } catch (IllegalArgumentException | IllegalStateException e) {
            return ResponseEntity.badRequest().body(Map.of("message", e.getMessage()));
        }
    }

    @GetMapping("/books/{id}")
    public ResponseEntity<?> getBook(
            @AuthenticationPrincipal UserDetails userDetails,
            @PathVariable Long id
    ) {
        if (!isStaff(userDetails)) return forbidden();
        try {
            return ResponseEntity.ok(bookService.getCatalogBook(id));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.status(404).body(Map.of("message", e.getMessage()));
        }
    }

    @PutMapping("/books/{id}")
    public ResponseEntity<?> updateBook(
            @AuthenticationPrincipal UserDetails userDetails,
            @PathVariable Long id,
            @RequestBody BookApprovalDto dto
    ) {
        if (!isStaff(userDetails)) return forbidden();
        try {
            CatalogBookDto saved = bookService.updateBookDirect(id, dto, actorName(userDetails));
            return ResponseEntity.ok(saved);
        } catch (BookService.WeeklyPickConflictException e) {
            return weeklyConflict(e);
        } catch (IllegalArgumentException | IllegalStateException e) {
            return ResponseEntity.badRequest().body(Map.of("message", e.getMessage()));
        }
    }

    @PostMapping("/duplicates")
    public ResponseEntity<?> checkDuplicates(
            @AuthenticationPrincipal UserDetails userDetails,
            @RequestBody BookApprovalDto dto,
            @RequestParam(required = false) Long excludeId
    ) {
        if (!isStaff(userDetails)) return forbidden();
        CatalogDuplicateCheckDto result = bookService.findDuplicates(dto, excludeId);
        return ResponseEntity.ok(result);
    }

    @GetMapping("/isbn/{isbn}")
    public ResponseEntity<?> lookupIsbn(
            @AuthenticationPrincipal UserDetails userDetails,
            @PathVariable String isbn
    ) {
        if (!isStaff(userDetails)) return forbidden();
        IsbnLookupDto result = openLibraryImportService.lookupByIsbn(isbn);
        return ResponseEntity.ok(result);
    }

    @GetMapping("/genres")
    public ResponseEntity<?> genres(
            @AuthenticationPrincipal UserDetails userDetails,
            @RequestParam(required = false) String q
    ) {
        if (!isStaff(userDetails)) return forbidden();
        List<String> list = CatalogGenreCatalog.search(q);
        return ResponseEntity.ok(Map.of("genres", list));
    }

    @GetMapping("/books/{id}/identifiers")
    public ResponseEntity<?> bookIdentifiers(
            @AuthenticationPrincipal UserDetails userDetails,
            @PathVariable Long id
    ) {
        if (!isStaff(userDetails)) return forbidden();
        List<BookIdentifierEntity> ids = identifierService.listForBook(id);
        return ResponseEntity.ok(Map.of("identifiers", ids));
    }

    @PostMapping("/pilot-import/dry-run")
    public ResponseEntity<?> pilotDryRun(@AuthenticationPrincipal UserDetails userDetails) {
        if (!isStaff(userDetails)) return forbidden();
        CatalogPilotImportReportDto report = pilotImportService.dryRun(actorName(userDetails));
        return ResponseEntity.ok(report);
    }

    @PostMapping("/pilot-import/apply")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<?> pilotApply(@AuthenticationPrincipal UserDetails userDetails) {
        if (!isStaff(userDetails)) return forbidden();
        if (!(userDetails instanceof UserEntity actor) || !UserRole.isAdmin(actor.getRole())) {
            return ResponseEntity.status(403).body(Map.of("message", "Pilot APPLY yalnızca ADMIN."));
        }
        try {
            return ResponseEntity.ok(pilotImportService.apply(actorName(userDetails)));
        } catch (IllegalStateException e) {
            return ResponseEntity.status(409).body(Map.of(
                    "code", "PILOT_APPLY_BLOCKED",
                    "message", e.getMessage()
            ));
        }
    }

    @GetMapping("/pilot-import/status")
    public ResponseEntity<?> pilotStatus(@AuthenticationPrincipal UserDetails userDetails) {
        if (!isStaff(userDetails)) return forbidden();
        return ResponseEntity.ok(Map.of(
                "applyEnabled", pilotImportService.isApplyEnabled(),
                "seedResource", CatalogPilotImportService.SEED_RESOURCE
        ));
    }

    @GetMapping("/language-audit/dry-run")
    public ResponseEntity<?> languageAuditDryRun(@AuthenticationPrincipal UserDetails userDetails) {
        if (!isStaff(userDetails)) return forbidden();
        return ResponseEntity.ok(languageAuditService.dryRunReport());
    }

    // --- Bestsellers (manual curation) ---

    @GetMapping("/bestsellers")
    public ResponseEntity<?> listBestsellers(@AuthenticationPrincipal UserDetails userDetails) {
        if (!isStaff(userDetails)) return forbidden();
        return ResponseEntity.ok(Map.of("items", bestsellerListService.listAll()));
    }

    @GetMapping("/bestsellers/{id}")
    public ResponseEntity<?> getBestseller(
            @AuthenticationPrincipal UserDetails userDetails,
            @PathVariable Long id) {
        if (!isStaff(userDetails)) return forbidden();
        try {
            return ResponseEntity.ok(bestsellerListService.get(id));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.status(404).body(Map.of("message", e.getMessage()));
        }
    }

    @PostMapping("/bestsellers")
    public ResponseEntity<?> createBestseller(
            @AuthenticationPrincipal UserDetails userDetails,
            @RequestBody BestsellerListDto dto) {
        if (!isStaff(userDetails)) return forbidden();
        try {
            return ResponseEntity.ok(bestsellerListService.create(dto, actorName(userDetails)));
        } catch (IllegalArgumentException | IllegalStateException e) {
            return ResponseEntity.badRequest().body(Map.of("message", e.getMessage()));
        }
    }

    @PutMapping("/bestsellers/{id}")
    public ResponseEntity<?> updateBestseller(
            @AuthenticationPrincipal UserDetails userDetails,
            @PathVariable Long id,
            @RequestBody BestsellerListDto dto) {
        if (!isStaff(userDetails)) return forbidden();
        try {
            return ResponseEntity.ok(bestsellerListService.update(id, dto, actorName(userDetails)));
        } catch (IllegalArgumentException | IllegalStateException e) {
            return ResponseEntity.badRequest().body(Map.of("message", e.getMessage()));
        }
    }

    @PutMapping("/bestsellers/{id}/items")
    public ResponseEntity<?> replaceBestsellerItems(
            @AuthenticationPrincipal UserDetails userDetails,
            @PathVariable Long id,
            @RequestBody List<BestsellerListItemDto> items) {
        if (!isStaff(userDetails)) return forbidden();
        try {
            return ResponseEntity.ok(bestsellerListService.replaceItems(id, items, actorName(userDetails)));
        } catch (IllegalArgumentException | IllegalStateException e) {
            return ResponseEntity.badRequest().body(Map.of("message", e.getMessage()));
        }
    }

    @PostMapping("/bestsellers/{id}/publish")
    public ResponseEntity<?> publishBestseller(
            @AuthenticationPrincipal UserDetails userDetails,
            @PathVariable Long id) {
        if (!isStaff(userDetails)) return forbidden();
        try {
            return ResponseEntity.ok(bestsellerListService.publish(id, actorName(userDetails)));
        } catch (IllegalArgumentException | IllegalStateException e) {
            return ResponseEntity.badRequest().body(Map.of("message", e.getMessage()));
        }
    }

    @PostMapping("/bestsellers/{id}/unpublish")
    public ResponseEntity<?> unpublishBestseller(
            @AuthenticationPrincipal UserDetails userDetails,
            @PathVariable Long id) {
        if (!isStaff(userDetails)) return forbidden();
        try {
            return ResponseEntity.ok(bestsellerListService.unpublish(id, actorName(userDetails)));
        } catch (IllegalArgumentException | IllegalStateException e) {
            return ResponseEntity.badRequest().body(Map.of("message", e.getMessage()));
        }
    }

    @GetMapping("/bestsellers/{id}/missing-books")
    public ResponseEntity<?> bestsellerMissingBooks(
            @AuthenticationPrincipal UserDetails userDetails,
            @PathVariable Long id) {
        if (!isStaff(userDetails)) return forbidden();
        try {
            return ResponseEntity.ok(bestsellerListService.missingBooksReport(id));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.status(404).body(Map.of("message", e.getMessage()));
        }
    }

    @DeleteMapping("/bestsellers/{id}")
    public ResponseEntity<?> deleteBestseller(
            @AuthenticationPrincipal UserDetails userDetails,
            @PathVariable Long id) {
        if (!isStaff(userDetails)) return forbidden();
        try {
            bestsellerListService.delete(id);
            return ResponseEntity.ok(Map.of("deleted", true));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.status(404).body(Map.of("message", e.getMessage()));
        }
    }

    // --- Store purchase links ---

    @GetMapping("/books/{id}/store-links")
    public ResponseEntity<?> listStoreLinks(
            @AuthenticationPrincipal UserDetails userDetails,
            @PathVariable Long id) {
        if (!isStaff(userDetails)) return forbidden();
        try {
            return ResponseEntity.ok(Map.of("links", bookStoreLinkService.listForBookAdmin(id)));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.status(404).body(Map.of("message", e.getMessage()));
        }
    }

    @PostMapping("/books/{id}/store-links")
    public ResponseEntity<?> upsertStoreLink(
            @AuthenticationPrincipal UserDetails userDetails,
            @PathVariable Long id,
            @RequestBody BookStoreLinkDto dto) {
        if (!isStaff(userDetails)) return forbidden();
        try {
            return ResponseEntity.ok(bookStoreLinkService.upsert(id, dto, actorName(userDetails)));
        } catch (IllegalArgumentException | IllegalStateException e) {
            return ResponseEntity.badRequest().body(Map.of("message", e.getMessage()));
        }
    }

    @PutMapping("/store-links/{linkId}")
    public ResponseEntity<?> updateStoreLink(
            @AuthenticationPrincipal UserDetails userDetails,
            @PathVariable Long linkId,
            @RequestBody BookStoreLinkDto dto) {
        if (!isStaff(userDetails)) return forbidden();
        try {
            return ResponseEntity.ok(bookStoreLinkService.update(linkId, dto, actorName(userDetails)));
        } catch (IllegalArgumentException | IllegalStateException e) {
            return ResponseEntity.badRequest().body(Map.of("message", e.getMessage()));
        }
    }

    @DeleteMapping("/store-links/{linkId}")
    public ResponseEntity<?> deleteStoreLink(
            @AuthenticationPrincipal UserDetails userDetails,
            @PathVariable Long linkId) {
        if (!isStaff(userDetails)) return forbidden();
        try {
            bookStoreLinkService.delete(linkId);
            return ResponseEntity.ok(Map.of("deleted", true));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.status(404).body(Map.of("message", e.getMessage()));
        }
    }

    @GetMapping("/store-links/gaps")
    public ResponseEntity<?> storeLinkGaps(
            @AuthenticationPrincipal UserDetails userDetails,
            @RequestParam(defaultValue = "ANY") String missing,
            @RequestParam(defaultValue = "100") int limit) {
        if (!isStaff(userDetails)) return forbidden();
        return ResponseEntity.ok(Map.of(
                "items", bookStoreLinkService.listStoreLinkGaps(missing, limit),
                "missing", missing
        ));
    }

    @GetMapping("/open-library/search")
    public ResponseEntity<?> openLibrarySearch(
            @AuthenticationPrincipal UserDetails userDetails,
            @RequestParam String q,
            @RequestParam(defaultValue = "20") int limit) {
        if (!isStaff(userDetails)) return forbidden();
        try {
            return ResponseEntity.ok(Map.of("items", openLibraryImportService.searchPreview(q, limit)));
        } catch (IllegalArgumentException | IllegalStateException e) {
            return ResponseEntity.badRequest().body(Map.of("message", e.getMessage()));
        }
    }

    @PostMapping("/open-library/import-work")
    public ResponseEntity<?> openLibraryImportWork(
            @AuthenticationPrincipal UserDetails userDetails,
            @RequestBody Map<String, Object> body) {
        if (!isStaff(userDetails)) return forbidden();
        try {
            String workKey = body.get("workKey") != null ? String.valueOf(body.get("workKey")) : null;
            // Default dry-run; APPLY only when dryRun is explicitly false.
            boolean dryRun = true;
            if (body.containsKey("dryRun")) {
                Object raw = body.get("dryRun");
                dryRun = !(Boolean.FALSE.equals(raw) || "false".equalsIgnoreCase(String.valueOf(raw)));
            }
            return ResponseEntity.ok(openLibraryImportService.importWork(workKey, dryRun));
        } catch (IllegalArgumentException | IllegalStateException e) {
            return ResponseEntity.badRequest().body(Map.of("message", e.getMessage()));
        }
    }

    @GetMapping("/merge-proposals")
    public ResponseEntity<?> mergeProposals(@AuthenticationPrincipal UserDetails userDetails) {
        if (!isStaff(userDetails)) return forbidden();
        return ResponseEntity.ok(Map.of("items", mergeService.listPending()));
    }

    @PostMapping("/merge-proposals/{id}/approve")
    public ResponseEntity<?> approveMerge(
            @AuthenticationPrincipal UserDetails userDetails,
            @PathVariable Long id
    ) {
        if (!isStaff(userDetails)) return forbidden();
        try {
            return ResponseEntity.ok(mergeService.approve(id, actorName(userDetails)));
        } catch (IllegalArgumentException | IllegalStateException e) {
            return ResponseEntity.badRequest().body(Map.of("message", e.getMessage()));
        }
    }

    @PostMapping("/merge-proposals/{id}/reject")
    public ResponseEntity<?> rejectMerge(
            @AuthenticationPrincipal UserDetails userDetails,
            @PathVariable Long id
    ) {
        if (!isStaff(userDetails)) return forbidden();
        try {
            CatalogMergeProposalEntity rejected = mergeService.reject(id, actorName(userDetails));
            return ResponseEntity.ok(rejected);
        } catch (IllegalArgumentException | IllegalStateException e) {
            return ResponseEntity.badRequest().body(Map.of("message", e.getMessage()));
        }
    }

    private ResponseEntity<?> weeklyConflict(BookService.WeeklyPickConflictException e) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("code", "WEEKLY_PICK_CONFLICT");
        body.put("message", e.getMessage());
        body.put("current", e.getCurrent());
        return ResponseEntity.status(409).body(body);
    }
}
