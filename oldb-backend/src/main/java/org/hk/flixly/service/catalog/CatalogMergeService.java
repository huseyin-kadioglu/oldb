package org.hk.flixly.service.catalog;

import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import org.hk.flixly.model.entity.BookEntity;
import org.hk.flixly.model.entity.CatalogMergeProposalEntity;
import org.hk.flixly.model.enums.CatalogMatchConfidence;
import org.hk.flixly.repository.BookIdentifierRepository;
import org.hk.flixly.repository.BookRepository;
import org.hk.flixly.repository.CatalogMergeProposalRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Safe merge: remaps soft book_id references then deletes the source book row.
 * Ambiguous matches never auto-merge — they create PENDING proposals.
 */
@Service
public class CatalogMergeService {

    private final CatalogMergeProposalRepository proposalRepository;
    private final BookRepository bookRepository;
    private final BookIdentifierRepository identifierRepository;
    private final CatalogIdentifierService identifierService;

    @PersistenceContext
    private EntityManager entityManager;

    public CatalogMergeService(
            CatalogMergeProposalRepository proposalRepository,
            BookRepository bookRepository,
            BookIdentifierRepository identifierRepository,
            CatalogIdentifierService identifierService) {
        this.proposalRepository = proposalRepository;
        this.bookRepository = bookRepository;
        this.identifierRepository = identifierRepository;
        this.identifierService = identifierService;
    }

    @Transactional
    public CatalogMergeProposalEntity propose(
            Long sourceBookId,
            Long targetBookId,
            String reason,
            String confidence,
            String evidence) {
        if (sourceBookId == null || targetBookId == null || sourceBookId.equals(targetBookId)) {
            throw new IllegalArgumentException("Geçerli kaynak ve hedef kitap gerekli");
        }
        if (!bookRepository.existsById(sourceBookId) || !bookRepository.existsById(targetBookId)) {
            throw new IllegalArgumentException("Kaynak veya hedef kitap bulunamadı");
        }
        if (CatalogMatchConfidence.EXACT.equals(confidence)) {
            // Exact merges still require explicit approve to protect user-linked IDs.
        }
        if (proposalRepository.existsBySourceBookIdAndTargetBookIdAndStatus(sourceBookId, targetBookId, "PENDING")) {
            return proposalRepository.findByStatusOrderByCreatedAtDesc("PENDING").stream()
                    .filter(p -> p.getSourceBookId().equals(sourceBookId) && p.getTargetBookId().equals(targetBookId))
                    .findFirst()
                    .orElseThrow();
        }
        return proposalRepository.save(CatalogMergeProposalEntity.builder()
                .sourceBookId(sourceBookId)
                .targetBookId(targetBookId)
                .reason(reason != null ? reason : "duplicate")
                .confidence(confidence != null ? confidence : CatalogMatchConfidence.AMBIGUOUS)
                .evidence(evidence)
                .status("PENDING")
                .build());
    }

    public List<CatalogMergeProposalEntity> listPending() {
        return proposalRepository.findByStatusOrderByCreatedAtDesc("PENDING");
    }

    @Transactional
    public Map<String, Object> approve(Long proposalId, String actor) {
        CatalogMergeProposalEntity proposal = proposalRepository.findById(proposalId)
                .orElseThrow(() -> new IllegalArgumentException("Birleştirme önerisi bulunamadı"));
        if (!"PENDING".equals(proposal.getStatus())) {
            throw new IllegalStateException("Öneri zaten çözülmüş");
        }
        Map<String, Object> result = mergeBooks(proposal.getSourceBookId(), proposal.getTargetBookId());
        proposal.setStatus("APPROVED");
        proposal.setResolvedAt(LocalDateTime.now());
        proposal.setResolvedBy(actor);
        proposalRepository.save(proposal);
        result.put("proposalId", proposalId);
        return result;
    }

    @Transactional
    public CatalogMergeProposalEntity reject(Long proposalId, String actor) {
        CatalogMergeProposalEntity proposal = proposalRepository.findById(proposalId)
                .orElseThrow(() -> new IllegalArgumentException("Birleştirme önerisi bulunamadı"));
        if (!"PENDING".equals(proposal.getStatus())) {
            throw new IllegalStateException("Öneri zaten çözülmüş");
        }
        proposal.setStatus("REJECTED");
        proposal.setResolvedAt(LocalDateTime.now());
        proposal.setResolvedBy(actor);
        return proposalRepository.save(proposal);
    }

    @Transactional
    public Map<String, Object> mergeBooks(Long sourceId, Long targetId) {
        if (sourceId.equals(targetId)) {
            throw new IllegalArgumentException("Kaynak ve hedef aynı olamaz");
        }
        BookEntity source = bookRepository.findById(sourceId)
                .orElseThrow(() -> new IllegalArgumentException("Kaynak kitap yok: " + sourceId));
        BookEntity target = bookRepository.findById(targetId)
                .orElseThrow(() -> new IllegalArgumentException("Hedef kitap yok: " + targetId));

        Map<String, Integer> remapped = new LinkedHashMap<>();
        remapped.put("user_book_map", remapPreferKeepTarget(
                "UPDATE user_book_map SET book_id = :target WHERE book_id = :source "
                        + "AND NOT EXISTS (SELECT 1 FROM user_book_map x WHERE x.user_id = user_book_map.user_id "
                        + "AND x.book_id = :target AND x.status = user_book_map.status)",
                sourceId, targetId));
        remapped.put("user_book_map_dropped", execute(
                "DELETE FROM user_book_map WHERE book_id = :source", sourceId, targetId));
        remapped.put("user_activity", remapPreferKeepTarget(
                "UPDATE user_activity SET book_id = :target WHERE book_id = :source "
                        + "AND NOT EXISTS (SELECT 1 FROM user_activity x WHERE x.user_id = user_activity.user_id "
                        + "AND x.book_id = :target AND COALESCE(x.status,'') = COALESCE(user_activity.status,''))",
                sourceId, targetId));
        remapped.put("user_activity_dropped", execute(
                "DELETE FROM user_activity WHERE book_id = :source", sourceId, targetId));
        remapped.put("notifications", execute(
                "UPDATE notifications SET book_id = :target WHERE book_id = :source", sourceId, targetId));
        remapped.put("profile_featured_books", remapPreferKeepTarget(
                "UPDATE profile_featured_books SET book_id = :target WHERE book_id = :source "
                        + "AND NOT EXISTS (SELECT 1 FROM profile_featured_books x WHERE x.user_id = profile_featured_books.user_id "
                        + "AND x.book_id = :target)",
                sourceId, targetId));
        remapped.put("profile_featured_books_dropped", execute(
                "DELETE FROM profile_featured_books WHERE book_id = :source", sourceId, targetId));
        remapped.put("profile_showcases", execute(
                "UPDATE profile_showcases SET book_id = :target WHERE book_id = :source", sourceId, targetId));
        remapped.put("profile_showcase_books", remapPreferKeepTarget(
                "UPDATE profile_showcase_books SET book_id = :target WHERE book_id = :source "
                        + "AND NOT EXISTS (SELECT 1 FROM profile_showcase_books x WHERE x.showcase_id = profile_showcase_books.showcase_id "
                        + "AND x.book_id = :target)",
                sourceId, targetId));
        remapped.put("profile_showcase_books_dropped", execute(
                "DELETE FROM profile_showcase_books WHERE book_id = :source", sourceId, targetId));
        remapped.put("comments", execute(
                "UPDATE comments SET target_id = :target WHERE target_type = 'BOOK' AND target_id = :source",
                sourceId, targetId));
        remapped.put("content_reports", execute(
                "UPDATE content_reports SET related_book_id = :target WHERE related_book_id = :source",
                sourceId, targetId));

        // Move identifiers that don't collide
        identifierRepository.findByBookId(sourceId).forEach(id -> {
            if (identifierRepository.findByIdTypeAndIdValue(id.getIdType(), id.getIdValue()).isEmpty()
                    || identifierRepository.findByIdTypeAndIdValue(id.getIdType(), id.getIdValue())
                    .map(row -> sourceId.equals(row.getBookId())).orElse(false)) {
                id.setBookId(targetId);
                identifierRepository.save(id);
            } else {
                identifierRepository.delete(id);
            }
        });

        // Fill empty target metadata from source without wiping target
        if (isBlank(target.getOpenLibraryKey()) && !isBlank(source.getOpenLibraryKey())) {
            target.setOpenLibraryKey(source.getOpenLibraryKey());
        }
        if (isBlank(target.getIsbn()) && !isBlank(source.getIsbn())) {
            target.setIsbn(source.getIsbn());
        }
        if (isBlank(target.getCoverUrl()) && !isBlank(source.getCoverUrl())) {
            target.setCoverUrl(source.getCoverUrl());
        }
        if (isBlank(target.getDescription()) && !isBlank(source.getDescription())) {
            target.setDescription(source.getDescription());
        }
        if (isBlank(target.getOriginalLanguage()) && !isBlank(source.getOriginalLanguage())) {
            target.setOriginalLanguage(source.getOriginalLanguage());
        }
        bookRepository.save(target);
        identifierService.syncFromBook(target);

        bookRepository.delete(source);

        Map<String, Object> out = new LinkedHashMap<>();
        out.put("sourceBookId", sourceId);
        out.put("targetBookId", targetId);
        out.put("remapped", remapped);
        out.put("keptTitle", target.getTitle());
        return out;
    }

    private int remapPreferKeepTarget(String sql, Long sourceId, Long targetId) {
        return execute(sql, sourceId, targetId);
    }

    private int execute(String sql, Long sourceId, Long targetId) {
        var q = entityManager.createNativeQuery(sql);
        if (sql.contains(":source")) {
            q.setParameter("source", sourceId);
        }
        if (sql.contains(":target")) {
            q.setParameter("target", targetId);
        }
        return q.executeUpdate();
    }

    private static boolean isBlank(String v) {
        return v == null || v.isBlank();
    }
}
