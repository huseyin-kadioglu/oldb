package org.hk.flixly.service;

import org.hk.flixly.model.BookDto;
import org.junit.jupiter.api.Test;
import java.util.List;
import static org.junit.jupiter.api.Assertions.assertEquals;

class BookDistributionTest {
    @Test
    void halvesRemainSeparateAndOldClientsKeepTheirTotals() {
        BookDto dto = new BookDto();
        BookService.attachRatingDistribution(dto, List.of(
                new Object[]{0.5, 1L}, new Object[]{1.5, 2L},
                new Object[]{2.0, 1L}, new Object[]{5.0, 1L}));
        assertEquals(List.of(20,0,0,0,0,0,20,40,0,20), dto.getHalfStarDistribution());
        assertEquals(List.of(20,0,0,60,20), dto.getRatingDistribution());
    }

    @Test
    void emptyDistribution() {
        BookDto dto = new BookDto();
        BookService.attachRatingDistribution(dto, List.of());
        assertEquals(java.util.Collections.nCopies(10, 0), dto.getHalfStarDistribution());
    }
}
