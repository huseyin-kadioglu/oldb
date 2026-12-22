package org.hk.flixly.service;

import org.hk.flixly.model.RankedShelfDto;
import org.hk.flixly.model.entity.BookEntity;
import org.hk.flixly.repository.ActivityRepository;
import org.hk.flixly.repository.AuthorRepository;
import org.hk.flixly.repository.BookRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class MostReadRankingServiceTest {

    @Mock ActivityRepository activityRepository;
    @Mock BookRepository bookRepository;
    @Mock AuthorRepository authorRepository;
    @Mock BookCommunityStatsService statsService;

    MostReadRankingService service;

    @BeforeEach
    void setUp() {
        service = new MostReadRankingService(activityRepository, bookRepository, authorRepository, statsService);
        ReflectionTestUtils.setField(service, "minBooks", 3);
        ReflectionTestUtils.setField(service, "minTopReaders", 2);
        ReflectionTestUtils.setField(service, "limit", 20);
    }

    @Test
    void hidesWhenInsufficientBooks() {
        when(activityRepository.findMostReadBookIdsSince(any(), anyInt())).thenReturn(List.of(
                new Object[]{1L, 5L},
                new Object[]{2L, 3L}
        ));
        assertNull(service.thisMonth());
    }

    @Test
    void hidesWhenTopReadersTooLow() {
        when(activityRepository.findMostReadBookIdsSince(any(), anyInt())).thenReturn(List.of(
                new Object[]{1L, 1L},
                new Object[]{2L, 1L},
                new Object[]{3L, 1L}
        ));
        BookEntity b1 = book(1L, "A");
        BookEntity b2 = book(2L, "B");
        BookEntity b3 = book(3L, "C");
        when(bookRepository.findAllById(any())).thenReturn(List.of(b1, b2, b3));
        when(authorRepository.findAllById(any())).thenReturn(List.of());
        assertNull(service.thisYear());
    }

    @Test
    void returnsRankedShelfWhenThresholdMet() {
        when(activityRepository.findMostReadBookIdsSince(any(), anyInt())).thenReturn(List.of(
                new Object[]{10L, 4L},
                new Object[]{11L, 3L},
                new Object[]{12L, 2L}
        ));
        when(bookRepository.findAllById(any())).thenReturn(List.of(
                book(10L, "Bir"), book(11L, "İki"), book(12L, "Üç")
        ));
        when(authorRepository.findAllById(any())).thenReturn(List.of());

        RankedShelfDto shelf = service.thisMonth();
        assertNotNull(shelf);
        assertEquals("MOST_READ", shelf.getKind());
        assertEquals("COMMUNITY_ACTIVITY", shelf.getRankingMethod());
        assertEquals(3, shelf.getItems().size());
        assertEquals(1, shelf.getItems().get(0).getRank());
        assertEquals(4L, shelf.getItems().get(0).getUniqueReaders());
    }

    private static BookEntity book(Long id, String title) {
        BookEntity b = new BookEntity();
        b.setId(id);
        b.setTitle(title);
        return b;
    }
}
