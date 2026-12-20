package org.hk.flixly.service.catalog;

import org.hk.flixly.model.entity.BookEntity;
import org.hk.flixly.model.entity.BookIdentifierEntity;
import org.hk.flixly.model.enums.CatalogIdType;
import org.hk.flixly.repository.BookIdentifierRepository;
import org.hk.flixly.service.CatalogGenreCatalog;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

@Service
public class CatalogIdentifierService {

    private final BookIdentifierRepository identifierRepository;

    public CatalogIdentifierService(BookIdentifierRepository identifierRepository) {
        this.identifierRepository = identifierRepository;
    }

    @Transactional
    public void syncFromBook(BookEntity book) {
        if (book == null || book.getId() == null) {
            return;
        }
        if (book.getOpenLibraryKey() != null && !book.getOpenLibraryKey().isBlank()) {
            upsert(book.getId(), CatalogIdType.OL_WORK, normalizeOlWork(book.getOpenLibraryKey()), true);
        }
        for (String isbn : splitIsbns(book.getIsbn())) {
            String digits = CatalogGenreCatalog.normalizeIsbn(isbn);
            if (digits.length() == 13) {
                upsert(book.getId(), CatalogIdType.ISBN_13, digits, false);
            } else if (digits.length() == 10) {
                upsert(book.getId(), CatalogIdType.ISBN_10, digits, false);
            }
        }
    }

    @Transactional
    public void upsert(Long bookId, String idType, String idValue, boolean preferred) {
        if (bookId == null || idType == null || idValue == null || idValue.isBlank()) {
            return;
        }
        String value = idValue.trim();
        Optional<BookIdentifierEntity> existing = identifierRepository.findByIdTypeAndIdValue(idType, value);
        if (existing.isPresent()) {
            BookIdentifierEntity row = existing.get();
            if (!bookId.equals(row.getBookId())) {
                // Collision: another book already owns this identity — leave for merge proposal.
                return;
            }
            if (preferred && !row.isPreferred()) {
                row.setPreferred(true);
                identifierRepository.save(row);
            }
            return;
        }
        identifierRepository.save(BookIdentifierEntity.builder()
                .bookId(bookId)
                .idType(idType)
                .idValue(value)
                .preferred(preferred)
                .build());
    }

    public Optional<Long> findBookIdByTypeValue(String idType, String idValue) {
        return identifierRepository.findByIdTypeAndIdValue(idType, idValue).map(BookIdentifierEntity::getBookId);
    }

    public List<BookIdentifierEntity> listForBook(Long bookId) {
        return identifierRepository.findByBookId(bookId);
    }

    public static String normalizeOlWork(String key) {
        if (key == null || key.isBlank()) {
            return "";
        }
        String k = key.trim();
        if (!k.startsWith("/works/")) {
            k = "/works/" + k.replace("/works/", "");
        }
        return k;
    }

    public static List<String> splitIsbns(String raw) {
        if (raw == null || raw.isBlank()) {
            return List.of();
        }
        Set<String> out = new LinkedHashSet<>();
        for (String part : raw.split("[,;\\s]+")) {
            if (!part.isBlank()) {
                out.add(part.trim());
            }
        }
        return new ArrayList<>(out);
    }
}
