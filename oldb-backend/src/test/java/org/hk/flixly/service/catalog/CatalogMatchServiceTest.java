package org.hk.flixly.service.catalog;

import org.hk.flixly.model.entity.AuthorEntity;
import org.hk.flixly.model.entity.BookEntity;
import org.hk.flixly.model.enums.CatalogMatchConfidence;
import org.hk.flixly.repository.AuthorRepository;
import org.hk.flixly.repository.BookRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class CatalogMatchServiceTest {

    private BookRepository bookRepository;
    private AuthorRepository authorRepository;
    private CatalogIdentifierService identifierService;
    private CatalogMatchService matchService;

    @BeforeEach
    void setUp() {
        bookRepository = mock(BookRepository.class);
        authorRepository = mock(AuthorRepository.class);
        identifierService = mock(CatalogIdentifierService.class);
        matchService = new CatalogMatchService(bookRepository, authorRepository, identifierService);
    }

    @Test
    void exactMatchByOpenLibraryKey() {
        BookEntity book = new BookEntity();
        book.setId(10L);
        book.setTitle("Algernon'a Çiçekler");
        when(bookRepository.findByOpenLibraryKey("/works/OL515754W")).thenReturn(book);

        var result = matchService.match(new CatalogMatchService.Candidate(
                "Algernon'a Çiçekler",
                "Flowers for Algernon",
                "Daniel Keyes",
                List.of(),
                "/works/OL515754W",
                1966
        ));
        assertEquals(CatalogMatchConfidence.EXACT, result.confidence());
        assertEquals(10L, result.book().getId());
    }

    @Test
    void ambiguousWhenMultipleTitleAuthorHits() {
        AuthorEntity author = new AuthorEntity();
        author.setId(3L);
        author.setName("Lev Tolstoy");
        BookEntity a = new BookEntity();
        a.setId(1L);
        a.setTitle("Anna Karenina");
        BookEntity b = new BookEntity();
        b.setId(2L);
        b.setTitle("Anna Karenina");
        when(authorRepository.findByName("Lev Tolstoy")).thenReturn(Optional.of(author));
        when(bookRepository.findByAuthorAndTitleIgnoreCase(eq(3L), eq("Anna Karenina"), isNull()))
                .thenReturn(List.of(a, b));
        when(identifierService.findBookIdByTypeValue(anyString(), anyString())).thenReturn(Optional.empty());
        when(bookRepository.findByNormalizedIsbn(anyString(), any())).thenReturn(List.of());

        var result = matchService.match(new CatalogMatchService.Candidate(
                "Anna Karenina",
                "Анна Каренина",
                "Lev Tolstoy",
                List.of(),
                null,
                1877
        ));
        assertEquals(CatalogMatchConfidence.AMBIGUOUS, result.confidence());
        assertEquals(2, result.candidates().size());
    }

    @Test
    void noneCreatesNewCandidate() {
        when(authorRepository.findByName(anyString())).thenReturn(Optional.empty());
        when(identifierService.findBookIdByTypeValue(anyString(), anyString())).thenReturn(Optional.empty());
        when(bookRepository.findByNormalizedIsbn(anyString(), any())).thenReturn(List.of());
        when(bookRepository.findByOpenLibraryKey(anyString())).thenReturn(null);
        when(bookRepository.findByTitleAndPublicationYear(anyString(), org.mockito.ArgumentMatchers.anyInt())).thenReturn(null);

        var result = matchService.match(new CatalogMatchService.Candidate(
                "Tutunamayanlar",
                "Tutunamayanlar",
                "Oğuz Atay",
                List.of(),
                null,
                1972
        ));
        assertEquals(CatalogMatchConfidence.NONE, result.confidence());
        assertTrue(result.book() == null);
    }
}
