package org.hk.flixly.service.catalog;

import org.hk.flixly.model.entity.AuthorEntity;
import org.hk.flixly.model.entity.BookEntity;
import org.hk.flixly.model.enums.CatalogIdType;
import org.hk.flixly.model.enums.CatalogMatchConfidence;
import org.hk.flixly.repository.AuthorRepository;
import org.hk.flixly.repository.BookRepository;
import org.hk.flixly.service.CatalogGenreCatalog;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

@Service
public class CatalogMatchService {

    private final BookRepository bookRepository;
    private final AuthorRepository authorRepository;
    private final CatalogIdentifierService identifierService;

    public CatalogMatchService(
            BookRepository bookRepository,
            AuthorRepository authorRepository,
            CatalogIdentifierService identifierService) {
        this.bookRepository = bookRepository;
        this.authorRepository = authorRepository;
        this.identifierService = identifierService;
    }

    public MatchResult match(Candidate candidate) {
        if (candidate == null) {
            return MatchResult.invalid("Aday boş");
        }
        if (candidate.title() == null || candidate.title().isBlank()) {
            return MatchResult.invalid("Başlık zorunlu");
        }
        if (candidate.authorName() == null || candidate.authorName().isBlank()) {
            return MatchResult.invalid("Yazar zorunlu");
        }

        // 1) Exact OL work
        if (candidate.openLibraryKey() != null && !candidate.openLibraryKey().isBlank()) {
            String ol = CatalogIdentifierService.normalizeOlWork(candidate.openLibraryKey());
            BookEntity byOl = bookRepository.findByOpenLibraryKey(ol);
            if (byOl != null) {
                return MatchResult.hit(byOl, CatalogMatchConfidence.EXACT, "open_library_key");
            }
            Optional<Long> id = identifierService.findBookIdByTypeValue(CatalogIdType.OL_WORK, ol);
            if (id.isPresent()) {
                return bookRepository.findById(id.get())
                        .map(b -> MatchResult.hit(b, CatalogMatchConfidence.EXACT, "book_identifiers.OL_WORK"))
                        .orElseGet(() -> MatchResult.none());
            }
        }

        // 2) Exact ISBN identity (any of provided ISBNs)
        List<BookEntity> isbnHits = new ArrayList<>();
        Set<Long> seen = new LinkedHashSet<>();
        for (String isbnRaw : candidate.isbns()) {
            String digits = CatalogGenreCatalog.normalizeIsbn(isbnRaw);
            if (digits.length() != 10 && digits.length() != 13) {
                continue;
            }
            String type = digits.length() == 13 ? CatalogIdType.ISBN_13 : CatalogIdType.ISBN_10;
            identifierService.findBookIdByTypeValue(type, digits).ifPresent(bookId -> {
                if (seen.add(bookId)) {
                    bookRepository.findById(bookId).ifPresent(isbnHits::add);
                }
            });
            for (BookEntity b : bookRepository.findByNormalizedIsbn(digits, null)) {
                if (seen.add(b.getId())) {
                    isbnHits.add(b);
                }
            }
        }
        if (isbnHits.size() == 1) {
            return MatchResult.hit(isbnHits.get(0), CatalogMatchConfidence.EXACT, "isbn");
        }
        if (isbnHits.size() > 1) {
            return MatchResult.ambiguous(isbnHits, "multiple_isbn_owners");
        }

        // 3) Title + author (LIKELY / AMBIGUOUS)
        Optional<AuthorEntity> author = authorRepository.findByName(candidate.authorName().trim());
        List<BookEntity> titleHits = new ArrayList<>();
        if (author.isPresent()) {
            Long authorId = author.get().getId();
            for (BookEntity b : bookRepository.findByAuthorAndTitleIgnoreCase(authorId, candidate.title().trim(), null)) {
                titleHits.add(b);
            }
            if (candidate.originalTitle() != null && !candidate.originalTitle().isBlank()) {
                for (BookEntity b : bookRepository.findByAuthorAndOriginalTitleIgnoreCase(
                        authorId, candidate.originalTitle().trim(), null)) {
                    if (titleHits.stream().noneMatch(x -> x.getId().equals(b.getId()))) {
                        titleHits.add(b);
                    }
                }
            }
        }

        // Soft normalized scan among author's books if exact ignore-case missed transliteration
        if (titleHits.isEmpty() && author.isPresent()) {
            String wantTitle = CatalogFieldGuard.normalizeTitle(candidate.title());
            String wantOriginal = CatalogFieldGuard.normalizeTitle(candidate.originalTitle());
            for (BookEntity b : bookRepository.findAllByAuthorId(author.get().getId())) {
                boolean titleMatch = CatalogFieldGuard.normalizeTitle(b.getTitle()).equals(wantTitle);
                boolean originalMatch = !wantOriginal.isEmpty()
                        && CatalogFieldGuard.normalizeTitle(b.getOriginalTitle()).equals(wantOriginal);
                if (titleMatch || originalMatch) {
                    titleHits.add(b);
                }
            }
        }

        if (titleHits.size() == 1) {
            return MatchResult.hit(titleHits.get(0), CatalogMatchConfidence.LIKELY, "title_author");
        }
        if (titleHits.size() > 1) {
            return MatchResult.ambiguous(titleHits, "multiple_title_author");
        }

        // Author missing or no title hit → new record (NONE), unless year+title collision without author
        if (candidate.publicationYear() != null && candidate.publicationYear() > 0) {
            BookEntity byTitleYear = bookRepository.findByTitleAndPublicationYear(
                    candidate.title().trim(), candidate.publicationYear());
            if (byTitleYear != null) {
                return MatchResult.ambiguous(List.of(byTitleYear), "title_year_without_author_confirm");
            }
        }

        return MatchResult.none();
    }

    public record Candidate(
            String title,
            String originalTitle,
            String authorName,
            List<String> isbns,
            String openLibraryKey,
            Integer publicationYear
    ) {
        public Candidate {
            if (isbns == null) {
                isbns = List.of();
            }
        }
    }

    public record MatchResult(
            String confidence,
            BookEntity book,
            List<BookEntity> candidates,
            String reason,
            boolean invalid,
            String invalidMessage
    ) {
        public static MatchResult none() {
            return new MatchResult(CatalogMatchConfidence.NONE, null, List.of(), "none", false, null);
        }

        public static MatchResult hit(BookEntity book, String confidence, String reason) {
            return new MatchResult(confidence, book, List.of(book), reason, false, null);
        }

        public static MatchResult ambiguous(List<BookEntity> books, String reason) {
            return new MatchResult(CatalogMatchConfidence.AMBIGUOUS, null, books, reason, false, null);
        }

        public static MatchResult invalid(String message) {
            return new MatchResult(CatalogMatchConfidence.NONE, null, List.of(), "invalid", true, message);
        }
    }
}
