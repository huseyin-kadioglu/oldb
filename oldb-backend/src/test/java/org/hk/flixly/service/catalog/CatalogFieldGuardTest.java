package org.hk.flixly.service.catalog;

import org.hk.flixly.model.entity.BookEntity;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CatalogFieldGuardTest {

    private final CatalogFieldGuard guard = new CatalogFieldGuard();

    @Test
    void blocksImportWhenFieldManuallyEdited() {
        BookEntity book = new BookEntity();
        book.setCoverUrl("https://cdn.example/cover.jpg");
        guard.markBookEdited(book, CatalogFieldGuard.COVER_URL);

        assertFalse(guard.canImportFill(book, CatalogFieldGuard.COVER_URL, book.getCoverUrl()));
        assertTrue(guard.canImportFill(book, CatalogFieldGuard.ISBN, book.getIsbn()));
    }

    @Test
    void allowsFillOnlyWhenBlankAndUnlocked() {
        BookEntity book = new BookEntity();
        assertTrue(guard.canImportFill(book, CatalogFieldGuard.ISBN, null));
        book.setIsbn("9786054629862");
        assertFalse(guard.canImportFill(book, CatalogFieldGuard.ISBN, book.getIsbn()));
    }

    @Test
    void normalizesTurkishTitlesForCompare() {
        assertTrue(CatalogFieldGuard.sameText("Kürk Mantolu Madonna", "kürk mantolu madonna"));
        assertTrue(CatalogFieldGuard.sameText("İstanbul", "istanbul"));
    }
}
