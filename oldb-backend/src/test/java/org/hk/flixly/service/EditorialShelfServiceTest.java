package org.hk.flixly.service;

import jakarta.persistence.EntityManager;
import org.hk.flixly.model.EditorialShelfDto;
import org.hk.flixly.model.entity.BookEntity;
import org.hk.flixly.model.entity.EditorialShelfEntity;
import org.hk.flixly.model.entity.EditorialShelfItemEntity;
import org.hk.flixly.model.enums.EditorialShelfStatus;
import org.hk.flixly.repository.AuthorRepository;
import org.hk.flixly.repository.BookRepository;
import org.hk.flixly.repository.EditorialShelfItemRepository;
import org.hk.flixly.repository.EditorialShelfRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class EditorialShelfServiceTest {

    @Mock EditorialShelfRepository shelfRepository;
    @Mock EditorialShelfItemRepository itemRepository;
    @Mock BookRepository bookRepository;
    @Mock AuthorRepository authorRepository;
    @Mock EntityManager entityManager;

    private EditorialShelfService service;

    @BeforeEach
    void setUp() {
        service = new EditorialShelfService(
                shelfRepository, itemRepository, bookRepository, authorRepository, entityManager);
    }

    @Test
    void publishedInWindowAppearsOnHome() {
        EditorialShelfEntity shelf = published(1L, LocalDate.now().minusDays(1), LocalDate.now().plusDays(1));
        when(shelfRepository.findByStatusOrderBySortOrderAscIdAsc(EditorialShelfStatus.PUBLISHED))
                .thenReturn(List.of(shelf));
        when(itemRepository.findByShelfIdOrderByPositionAsc(1L))
                .thenReturn(List.of(item(1L, 10L, 1)));
        BookEntity book = new BookEntity();
        book.setId(10L);
        book.setTitle("Saatleri Ayarlama");
        when(bookRepository.findAllById(List.of(10L))).thenReturn(List.of(book));

        List<EditorialShelfDto> home = service.publishedHomeShelves();
        assertEquals(1, home.size());
        assertEquals("Editör seçkisi", home.get(0).getTitle());
        assertEquals(1, home.get(0).getBooks().size());
    }

    @Test
    void draftInactiveAndOutOfWindowStayOffHome() {
        EditorialShelfEntity future = published(2L, LocalDate.now().plusDays(2), LocalDate.now().plusDays(5));
        EditorialShelfEntity past = published(3L, LocalDate.now().minusDays(10), LocalDate.now().minusDays(1));
        when(shelfRepository.findByStatusOrderBySortOrderAscIdAsc(EditorialShelfStatus.PUBLISHED))
                .thenReturn(List.of(future, past));

        assertTrue(service.publishedHomeShelves().isEmpty());
        assertFalse(EditorialShelfService.inWindow(future, LocalDate.now()));
        assertFalse(EditorialShelfService.inWindow(past, LocalDate.now()));
    }

    @Test
    void emptyPublishedShelfIsHidden() {
        EditorialShelfEntity shelf = published(4L, null, null);
        when(shelfRepository.findByStatusOrderBySortOrderAscIdAsc(EditorialShelfStatus.PUBLISHED))
                .thenReturn(List.of(shelf));
        when(itemRepository.findByShelfIdOrderByPositionAsc(4L)).thenReturn(List.of());
        when(bookRepository.findAllById(List.of())).thenReturn(List.of());

        assertTrue(service.publishedHomeShelves().isEmpty());
    }

    @Test
    void discoverOnlyShelfStaysOffHomeAndHomeOnlyStaysOffDiscover() {
        EditorialShelfEntity discoverOnly = published(5L, null, null);
        discoverOnly.setPlacement("DISCOVER");
        EditorialShelfEntity homeOnly = published(6L, null, null);
        homeOnly.setPlacement("HOME");
        when(shelfRepository.findByStatusOrderBySortOrderAscIdAsc(EditorialShelfStatus.PUBLISHED))
                .thenReturn(List.of(discoverOnly, homeOnly));
        when(itemRepository.findByShelfIdOrderByPositionAsc(5L))
                .thenReturn(List.of(item(5L, 10L, 1)));
        when(itemRepository.findByShelfIdOrderByPositionAsc(6L))
                .thenReturn(List.of(item(6L, 11L, 1)));
        BookEntity discoverBook = new BookEntity();
        discoverBook.setId(10L);
        discoverBook.setTitle("Keşfet kitabı");
        BookEntity homeBook = new BookEntity();
        homeBook.setId(11L);
        homeBook.setTitle("Ana sayfa kitabı");
        when(bookRepository.findAllById(List.of(10L))).thenReturn(List.of(discoverBook));
        when(bookRepository.findAllById(List.of(11L))).thenReturn(List.of(homeBook));

        List<EditorialShelfDto> home = service.publishedHomeShelves();
        List<EditorialShelfDto> discover = service.publishedDiscoverShelves();
        assertEquals(1, home.size());
        assertEquals(6L, home.get(0).getId());
        assertEquals(1, discover.size());
        assertEquals(5L, discover.get(0).getId());
    }

    private static EditorialShelfEntity published(Long id, LocalDate start, LocalDate end) {
        return EditorialShelfEntity.builder()
                .id(id)
                .title("Editör seçkisi")
                .status(EditorialShelfStatus.PUBLISHED)
                .sortOrder(1)
                .startsOn(start)
                .endsOn(end)
                .build();
    }

    private static EditorialShelfItemEntity item(Long shelfId, Long bookId, int position) {
        return EditorialShelfItemEntity.builder()
                .id(1L)
                .shelfId(shelfId)
                .bookId(bookId)
                .position(position)
                .build();
    }
}
