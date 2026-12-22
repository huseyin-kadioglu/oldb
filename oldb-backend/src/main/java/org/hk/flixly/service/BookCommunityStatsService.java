package org.hk.flixly.service;

import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import jakarta.persistence.Query;
import org.hk.flixly.model.BookDto;
import org.hk.flixly.model.CommunityBookDto;
import org.hk.flixly.model.DiscoverBookDto;
import org.hk.flixly.model.RankedBookDto;
import org.hk.flixly.model.RankedShelfDto;
import org.springframework.stereotype.Service;

import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Kitap kartı topluluk sayıları.
 * Yalnızca aktif hesaplar (users.status = true) sayılır.
 * Silinen hesabın ilişkileri AccountDeletionService ile kalktığı için sayı düşer.
 * Aynı kullanıcı + kitap bir kez sayılır.
 */
@Service
public class BookCommunityStatsService {

    public record Counts(
            long readCount,
            long libraryCount,
            long likeCount,
            long currentlyReadingCount,
            long favoriteCount
    ) {
        static final Counts ZERO = new Counts(0, 0, 0, 0, 0);
    }

    @PersistenceContext
    private EntityManager entityManager;

    public Map<Long, Counts> countsFor(Collection<Long> bookIds) {
        Map<Long, Counts> result = new HashMap<>();
        if (bookIds == null || bookIds.isEmpty()) {
            return result;
        }
        List<Long> ids = bookIds.stream().filter(id -> id != null && id > 0).distinct().toList();
        if (ids.isEmpty()) {
            return result;
        }
        for (Long id : ids) {
            result.put(id, Counts.ZERO);
        }

        merge(result, query("""
                SELECT book_id, COUNT(*) FROM (
                    SELECT DISTINCT user_id, book_id FROM (
                        SELECT ua.user_id, ua.book_id
                        FROM user_activity ua
                        JOIN users u ON u.id = ua.user_id AND u.status = true
                        WHERE ua.status IN ('READ', 'COMPLETED')
                          AND ua.book_id IN (:ids)
                        UNION
                        SELECT m.user_id, m.book_id
                        FROM user_book_map m
                        JOIN users u ON u.id = m.user_id AND u.status = true
                        WHERE m.status IN ('READ', 'COMPLETED')
                          AND m.book_id IN (:ids)
                    ) reads
                ) t
                GROUP BY book_id
                """, ids), 0);

        merge(result, statusCounts(ids, "LIBRARY"), 1);
        merge(result, statusCounts(ids, "LIKE"), 2);
        merge(result, query("""
                SELECT m.book_id, COUNT(DISTINCT m.user_id)
                FROM user_book_map m
                JOIN users u ON u.id = m.user_id AND u.status = true
                WHERE m.book_id IN (:ids)
                  AND m.status = 'READLIST'
                  AND (m.reading_started_at IS NOT NULL OR COALESCE(m.current_page, 0) > 0)
                GROUP BY m.book_id
                """, ids), 3);
        merge(result, statusCounts(ids, "FAVOURITE"), 4);
        return result;
    }

    public void apply(CommunityBookDto dto, Map<Long, Counts> counts) {
        if (dto == null || dto.getId() == null) {
            return;
        }
        Counts c = counts.getOrDefault(dto.getId(), Counts.ZERO);
        dto.setReadCount(c.readCount());
        dto.setLibraryCount(c.libraryCount());
        dto.setLikeCount(c.likeCount());
        dto.setCurrentlyReadingCount(c.currentlyReadingCount());
        dto.setFavoriteCount(c.favoriteCount());
    }

    public void apply(DiscoverBookDto dto, Map<Long, Counts> counts) {
        if (dto == null || dto.getId() == null) {
            return;
        }
        Counts c = counts.getOrDefault(dto.getId(), Counts.ZERO);
        dto.setReadCount(c.readCount());
        dto.setLibraryCount(c.libraryCount());
        dto.setLikeCount(c.likeCount());
        dto.setCurrentlyReadingCount(c.currentlyReadingCount());
        dto.setFavoriteCount(c.favoriteCount());
    }

    public void apply(BookDto dto, Map<Long, Counts> counts) {
        if (dto == null || dto.getId() == null) {
            return;
        }
        Counts c = counts.getOrDefault(dto.getId(), Counts.ZERO);
        dto.setReadCount(c.readCount());
        dto.setLibraryCount(c.libraryCount());
        dto.setLikeCount(c.likeCount());
        dto.setHowManyPplLiked(c.likeCount());
        dto.setCurrentlyReadingCount(c.currentlyReadingCount());
        dto.setFavoriteCount(c.favoriteCount());
        dto.setHowManyPplFavourited(c.favoriteCount());
    }

    public void apply(RankedBookDto dto, Map<Long, Counts> counts) {
        if (dto == null || dto.getId() == null) {
            return;
        }
        Counts c = counts.getOrDefault(dto.getId(), Counts.ZERO);
        dto.setReadCount(c.readCount());
        dto.setLibraryCount(c.libraryCount());
        dto.setLikeCount(c.likeCount());
        dto.setCurrentlyReadingCount(c.currentlyReadingCount());
        dto.setFavoriteCount(c.favoriteCount());
    }

    public void attachCommunity(List<CommunityBookDto> books) {
        if (books == null || books.isEmpty()) {
            return;
        }
        Map<Long, Counts> counts = countsFor(books.stream().map(CommunityBookDto::getId).toList());
        books.forEach(book -> apply(book, counts));
    }

    public void attachDiscover(List<DiscoverBookDto> books) {
        if (books == null || books.isEmpty()) {
            return;
        }
        Map<Long, Counts> counts = countsFor(books.stream().map(DiscoverBookDto::getId).toList());
        books.forEach(book -> apply(book, counts));
    }

    public void attachBooks(List<BookDto> books) {
        if (books == null || books.isEmpty()) {
            return;
        }
        Map<Long, Counts> counts = countsFor(books.stream().map(BookDto::getId).toList());
        books.forEach(book -> apply(book, counts));
    }

    public void attachShelf(RankedShelfDto shelf) {
        if (shelf == null || shelf.getItems() == null || shelf.getItems().isEmpty()) {
            return;
        }
        Map<Long, Counts> counts = countsFor(shelf.getItems().stream().map(RankedBookDto::getId).toList());
        shelf.getItems().forEach(book -> apply(book, counts));
    }

    private List<Object[]> statusCounts(List<Long> ids, String status) {
        Query query = entityManager.createNativeQuery("""
                SELECT m.book_id, COUNT(DISTINCT m.user_id)
                FROM user_book_map m
                JOIN users u ON u.id = m.user_id AND u.status = true
                WHERE m.book_id IN (:ids)
                  AND m.status = :status
                GROUP BY m.book_id
                """);
        query.setParameter("ids", ids);
        query.setParameter("status", status);
        @SuppressWarnings("unchecked")
        List<Object[]> rows = query.getResultList();
        return rows;
    }

    private List<Object[]> query(String sql, List<Long> ids) {
        Query query = entityManager.createNativeQuery(sql);
        query.setParameter("ids", ids);
        @SuppressWarnings("unchecked")
        List<Object[]> rows = query.getResultList();
        return rows;
    }

    private static void merge(Map<Long, Counts> target, List<Object[]> rows, int field) {
        if (rows == null) {
            return;
        }
        for (Object[] row : rows) {
            if (row == null || row[0] == null) {
                continue;
            }
            long bookId = ((Number) row[0]).longValue();
            long value = row[1] == null ? 0L : ((Number) row[1]).longValue();
            Counts prev = target.getOrDefault(bookId, Counts.ZERO);
            target.put(bookId, switch (field) {
                case 0 -> new Counts(value, prev.libraryCount(), prev.likeCount(), prev.currentlyReadingCount(), prev.favoriteCount());
                case 1 -> new Counts(prev.readCount(), value, prev.likeCount(), prev.currentlyReadingCount(), prev.favoriteCount());
                case 2 -> new Counts(prev.readCount(), prev.libraryCount(), value, prev.currentlyReadingCount(), prev.favoriteCount());
                case 3 -> new Counts(prev.readCount(), prev.libraryCount(), prev.likeCount(), value, prev.favoriteCount());
                default -> new Counts(prev.readCount(), prev.libraryCount(), prev.likeCount(), prev.currentlyReadingCount(), value);
            });
        }
    }
}
