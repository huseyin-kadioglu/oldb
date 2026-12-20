package org.hk.flixly.service;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class BookStoreLinkSecondaryTextTest {

    @Test
    void isbnBecomesSecondaryText() {
        assertEquals("ISBN 9786053322122", BookStoreLinkService.secondaryTextFor("9786053322122"));
        assertEquals("ISBN 9786053322122", BookStoreLinkService.secondaryTextFor("  9786053322122  "));
    }

    @Test
    void blankIsbnYieldsNull() {
        assertNull(BookStoreLinkService.secondaryTextFor(null));
        assertNull(BookStoreLinkService.secondaryTextFor(""));
        assertNull(BookStoreLinkService.secondaryTextFor("   "));
    }
}
