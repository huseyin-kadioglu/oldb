package org.hk.flixly.service;

import org.hk.flixly.model.BestsellerListDto;
import org.hk.flixly.model.BestsellerListItemDto;
import org.hk.flixly.model.RankedShelfDto;
import org.hk.flixly.model.entity.BestsellerListEntity;
import org.hk.flixly.model.entity.BookEntity;
import org.hk.flixly.model.enums.BestsellerListStatus;
import org.hk.flixly.model.enums.BestsellerListType;
import jakarta.persistence.EntityManager;
import org.hk.flixly.repository.AuthorRepository;
import org.hk.flixly.repository.BestsellerListItemRepository;
import org.hk.flixly.repository.BestsellerListRepository;
import org.hk.flixly.repository.BookRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class BestsellerListServiceTest {

    @Mock BestsellerListRepository listRepository;
    @Mock BestsellerListItemRepository itemRepository;
    @Mock BookRepository bookRepository;
    @Mock AuthorRepository authorRepository;
    @Mock EntityManager entityManager;

    BestsellerListService service;

    @BeforeEach
    void setUp() {
        service = new BestsellerListService(
                listRepository, itemRepository, bookRepository, authorRepository, entityManager);
    }

    @Test
    void createStartsAsDraft() {
        when(listRepository.save(any())).thenAnswer(inv -> {
            BestsellerListEntity e = inv.getArgument(0);
            e.setId(10L);
            return e;
        });
        when(itemRepository.findByListIdOrderByRankPositionAsc(10L)).thenReturn(List.of());

        BestsellerListDto dto = BestsellerListDto.builder()
                .listType(BestsellerListType.WEEKLY)
                .title("Haftalık")
                .sourceName("Kaynak")
                .periodStart(LocalDate.of(2026, 12, 1))
                .periodEnd(LocalDate.of(2026, 12, 7))
                .build();

        BestsellerListDto saved = service.create(dto, "admin");
        assertEquals(BestsellerListStatus.DRAFT, saved.getStatus());
        assertEquals(10L, saved.getId());
    }

    @Test
    void publishRejectsMissingCatalogBooks() {
        BestsellerListEntity entity = BestsellerListEntity.builder()
                .id(1L)
                .listType(BestsellerListType.WEEKLY)
                .title("Haftalık")
                .sourceName("Kaynak")
                .periodStart(LocalDate.of(2026, 12, 1))
                .periodEnd(LocalDate.of(2026, 12, 7))
                .status(BestsellerListStatus.DRAFT)
                .build();
        when(listRepository.findById(1L)).thenReturn(Optional.of(entity));
        when(itemRepository.findByListIdOrderByRankPositionAsc(1L)).thenReturn(List.of(
                org.hk.flixly.model.entity.BestsellerListItemEntity.builder()
                        .listId(1L).bookId(999L).rankPosition(1).build()
        ));
        when(bookRepository.findAllById(List.of(999L))).thenReturn(List.of());

        assertThrows(IllegalStateException.class, () -> service.publish(1L, "admin"));
        verify(listRepository, never()).save(entity);
    }

    @Test
    void publishedShelfHidesExpiredPeriod() {
        BestsellerListEntity entity = BestsellerListEntity.builder()
                .id(8L)
                .listType(BestsellerListType.WEEKLY)
                .title("Eski")
                .sourceName("Kaynak")
                .periodStart(LocalDate.now().minusDays(14))
                .periodEnd(LocalDate.now().minusDays(1))
                .status(BestsellerListStatus.PUBLISHED)
                .build();
        when(listRepository.findFirstByListTypeAndStatusOrderByPeriodEndDescUpdatedAtDesc(
                BestsellerListType.WEEKLY, BestsellerListStatus.PUBLISHED))
                .thenReturn(Optional.of(entity));
        assertNull(service.publishedShelf(BestsellerListType.WEEKLY));
    }

    @Test
    void publishedShelfReturnsNullWhenUnpublished() {
        when(listRepository.findFirstByListTypeAndStatusOrderByPeriodEndDescUpdatedAtDesc(
                BestsellerListType.WEEKLY, BestsellerListStatus.PUBLISHED))
                .thenReturn(Optional.empty());
        assertNull(service.publishedShelf(BestsellerListType.WEEKLY));
    }

    @Test
    void publishedShelfSkipsMissingBooksWithoutFabricating() {
        BestsellerListEntity entity = BestsellerListEntity.builder()
                .id(5L)
                .listType(BestsellerListType.MONTHLY)
                .title("Aylık")
                .sourceName("Kaynak")
                .periodStart(LocalDate.now().minusDays(3))
                .periodEnd(LocalDate.now().plusDays(3))
                .status(BestsellerListStatus.PUBLISHED)
                .build();
        when(listRepository.findFirstByListTypeAndStatusOrderByPeriodEndDescUpdatedAtDesc(
                BestsellerListType.MONTHLY, BestsellerListStatus.PUBLISHED))
                .thenReturn(Optional.of(entity));
        when(itemRepository.findByListIdOrderByRankPositionAsc(5L)).thenReturn(List.of(
                org.hk.flixly.model.entity.BestsellerListItemEntity.builder()
                        .listId(5L).bookId(1L).rankPosition(1).build(),
                org.hk.flixly.model.entity.BestsellerListItemEntity.builder()
                        .listId(5L).bookId(2L).rankPosition(2).build()
        ));
        BookEntity book = new BookEntity();
        book.setId(1L);
        book.setTitle("Var");
        when(bookRepository.findAllById(any())).thenReturn(List.of(book));

        RankedShelfDto shelf = service.publishedShelf(BestsellerListType.MONTHLY);
        assertNotNull(shelf);
        assertEquals(1, shelf.getItems().size());
        assertEquals(1, shelf.getItems().get(0).getRank());
        assertEquals("MANUAL_CURATED", shelf.getRankingMethod());
        assertEquals("SINGLE", shelf.getSourceKind());
        assertEquals("Kaynak", shelf.getSourceName());
    }

    @Test
    void mixedSourceNameIsMarkedMultiWithoutClaimingACombinedRanking() {
        assertEquals("MULTI", BestsellerListService.sourceKind("Kitapyurdu / D&R (manuel seçim)"));
        assertEquals("SINGLE", BestsellerListService.sourceKind("Kitapyurdu"));
    }

    @Test
    void replaceItemsRejectsDuplicateRanks() {
        when(listRepository.findById(3L)).thenReturn(Optional.of(BestsellerListEntity.builder()
                .id(3L).listType(BestsellerListType.WEEKLY).title("t").sourceName("s")
                .periodStart(LocalDate.now()).periodEnd(LocalDate.now())
                .status(BestsellerListStatus.DRAFT).build()));

        assertThrows(IllegalArgumentException.class, () -> service.replaceItems(3L, List.of(
                BestsellerListItemDto.builder().bookId(1L).rank(1).build(),
                BestsellerListItemDto.builder().bookId(2L).rank(1).build()
        ), "admin"));
    }
}
