package org.hk.flixly.service;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;

class ContentFilterTest {

    private final ContentFilter filter = new ContentFilter();

    @Test
    void allowsNormalText() {
        assertDoesNotThrow(() -> filter.validateUserText("Bu kitap çok güzeldi.", "Yorum"));
    }

    @Test
    void rejectsSpammyLinks() {
        assertThrows(IllegalArgumentException.class, () ->
                filter.validateUserText("http://a.com http://b.com http://c.com", "Yorum"));
    }
}
