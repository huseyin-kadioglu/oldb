package org.hk.flixly.service;

import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import jakarta.persistence.Query;
import org.hk.flixly.model.RankedBookDto;
import org.hk.flixly.model.RankedShelfDto;
import org.hk.flixly.model.entity.AuthorEntity;
import org.hk.flixly.model.entity.BookEntity;
import org.hk.flixly.repository.AuthorRepository;
import org.hk.flixly.repository.BookRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.Locale;
import java.util.stream.Collectors;

/**
 * Topluluk rafları. Sayılar benzersiz aktif kullanıcıdır.
 * Favori metriği FAVOURITE ilişkisidir; LIKE ve profildeki dört vitrin kitabı ayrıdır.
 * Radar yalnızca created_at dolu READLIST/SHOPPING satırlarını kullanır.
 */
@Service
public class CommunityRankingService {

    public static final String CURRENTLY_READING = "CURRENTLY_READING";
    public static final String LIBRARY = "LIBRARY";
    public static final String FAVOURITES = "FAVOURITES";
    public static final String RADAR = "RADAR";
    public static final String TOP_RATED = "TOP_RATED";

    private final BookRepository bookRepository;
    private final AuthorRepository authorRepository;
    private final BookCommunityStatsService statsService;

    @PersistenceContext
    private EntityManager entityManager;

    @Value("${catalog.rankings.community.limit:20}")
    private int limit;

    /** Tek bir 5 yıldızın listeye girmemesi için gereken en az benzersiz puan. */
    @Value("${catalog.rankings.top-rated.min-ratings:3}")
    private int minRatings;

    public CommunityRankingService(
            BookRepository bookRepository,
            AuthorRepository authorRepository,
            BookCommunityStatsService statsService) {
        this.bookRepository = bookRepository;
        this.authorRepository = authorRepository;
        this.statsService = statsService;
    }

    public RankedShelfDto currentlyReading() {
        return shelf(
                CURRENTLY_READING,
                "OLDB şu an ne okuyor?",
                "COMMUNITY_ACTIVITY",
                null,
                null,
                rows("""
                        SELECT m.book_id, COUNT(DISTINCT m.user_id) AS cnt
                        FROM user_book_map m
                        JOIN users u ON u.id = m.user_id AND u.status = true
                        WHERE m.status = 'READLIST'
                          AND (m.reading_started_at IS NOT NULL OR COALESCE(m.current_page, 0) > 0)
                        GROUP BY m.book_id
                        ORDER BY cnt DESC, m.book_id ASC
                        LIMIT :limit
                        """)
        );
    }

    public RankedShelfDto libraryEssentials() {
        return shelf(
                LIBRARY,
                "Kütüphanelerin vazgeçilmezleri",
                "COMMUNITY_ACTIVITY",
                null,
                null,
                statusRows("LIBRARY")
        );
    }

    public RankedShelfDto mostFavourited() {
        return shelf(
                FAVOURITES,
                "En çok favorilere eklenenler",
                "FAVOURITE",
                null,
                null,
                statusRows("FAVOURITE")
        );
    }

    public RankedShelfDto readersRadar() {
        LocalDate end = LocalDate.now();
        LocalDate start = end.minusDays(6);
        LocalDateTime from = start.atStartOfDay();
        Query query = entityManager.createNativeQuery("""
                SELECT m.book_id, COUNT(DISTINCT m.user_id) AS cnt
                FROM user_book_map m
                JOIN users u ON u.id = m.user_id AND u.status = true
                WHERE m.status IN ('READLIST', 'SHOPPING')
                  AND m.created_at IS NOT NULL
                  AND m.created_at >= :from
                GROUP BY m.book_id
                ORDER BY cnt DESC, m.book_id ASC
                LIMIT :limit
                """);
        query.setParameter("from", from);
        query.setParameter("limit", limit);
        return shelf(RADAR, "Okurların radarında", "CREATED_AT", start, end, list(query));
    }

    /**
     * Ağırlıklı puan: (v / (v + m)) * R + (m / (v + m)) * C
     * R kitabın kullanıcı başına tek puan ortalaması, v benzersiz puan sayısı,
     * m eşik, C katalogdaki kullanıcı-kitap puanlarının ortalaması.
     * v &lt; m olan kitap listeye girmez.
     */
    public RankedShelfDto topRated() {
        Query meanQuery = entityManager.createNativeQuery("""
                SELECT COALESCE(AVG(rating), 0)
                FROM (
                    SELECT ua.book_id, ua.user_id, MAX(ua.rating) AS rating
                    FROM user_activity ua
                    JOIN users u ON u.id = ua.user_id AND u.status = true
                    WHERE ua.rating IS NOT NULL AND ua.rating > 0
                    GROUP BY ua.book_id, ua.user_id
                ) rated
                """);
        Number mean = (Number) meanQuery.getSingleResult();
        double catalogMean = mean == null ? 0 : mean.doubleValue();
        if (catalogMean <= 0) {
            return null;
        }

        Query query = entityManager.createNativeQuery("""
                SELECT book_id, cnt
                FROM (
                    SELECT book_id,
                           AVG(rating) AS avg_rating,
                           COUNT(*) AS cnt,
                           ((COUNT(*) / (COUNT(*) + :m)) * AVG(rating))
                             + ((:m / (COUNT(*) + :m)) * :c) AS score
                    FROM (
                        SELECT ua.book_id, ua.user_id, MAX(ua.rating) AS rating
                        FROM user_activity ua
                        JOIN users u ON u.id = ua.user_id AND u.status = true
                        WHERE ua.rating IS NOT NULL AND ua.rating > 0
                        GROUP BY ua.book_id, ua.user_id
                    ) per_user
                    GROUP BY book_id
                    HAVING COUNT(*) >= :m
                ) ranked
                ORDER BY score DESC, cnt DESC, book_id ASC
                LIMIT :limit
                """);
        query.setParameter("m", (double) minRatings);
        query.setParameter("c", catalogMean);
        query.setParameter("limit", limit);
        return shelf(TOP_RATED, "En yüksek puanlı kitaplar", "WEIGHTED_RATING", null, null, list(query));
    }

    public RankedShelfDto byKind(String kind) {
        if (kind == null) {
            return null;
        }
        return switch (kind.trim().toUpperCase(Locale.ROOT)) {
            case CURRENTLY_READING, "CURRENTLY-READING" -> currentlyReading();
            case LIBRARY, "LIBRARY-ESSENTIALS" -> libraryEssentials();
            case FAVOURITES, "FAVORITES", "MOST-FAVOURITED" -> mostFavourited();
            case RADAR, "READERS-RADAR" -> readersRadar();
            case TOP_RATED, "TOP-RATED" -> topRated();
            default -> null;
        };
    }

    private List<Object[]> statusRows(String status) {
        Query query = entityManager.createNativeQuery("""
                SELECT m.book_id, COUNT(DISTINCT m.user_id) AS cnt
                FROM user_book_map m
                JOIN users u ON u.id = m.user_id AND u.status = true
                WHERE m.status = :status
                GROUP BY m.book_id
                ORDER BY cnt DESC, m.book_id ASC
                LIMIT :limit
                """);
        query.setParameter("status", status);
        query.setParameter("limit", limit);
        return list(query);
    }

    private List<Object[]> rows(String sql) {
        Query query = entityManager.createNativeQuery(sql);
        query.setParameter("limit", limit);
        return list(query);
    }

    @SuppressWarnings("unchecked")
    private static List<Object[]> list(Query query) {
        return query.getResultList();
    }

    private RankedShelfDto shelf(
            String kind,
            String title,
            String method,
            LocalDate start,
            LocalDate end,
            List<Object[]> rows) {
        if (rows == null || rows.isEmpty()) {
            return null;
        }
        Map<Long, Long> scores = new LinkedHashMap<>();
        for (Object[] row : rows) {
            scores.put(((Number) row[0]).longValue(), ((Number) row[1]).longValue());
        }
        Map<Long, BookEntity> books = bookRepository.findAllById(scores.keySet()).stream()
                .collect(Collectors.toMap(BookEntity::getId, b -> b));
        Set<Long> authorIds = books.values().stream()
                .map(BookEntity::getAuthorId)
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());
        Map<Long, String> authors = authorIds.isEmpty()
                ? Map.of()
                : authorRepository.findAllById(authorIds).stream()
                .collect(Collectors.toMap(AuthorEntity::getId, AuthorEntity::getName));

        List<RankedBookDto> items = new ArrayList<>();
        int rank = 1;
        for (Map.Entry<Long, Long> entry : scores.entrySet()) {
            BookEntity book = books.get(entry.getKey());
            if (book == null) {
                continue;
            }
            items.add(RankedBookDto.builder()
                    .rank(rank++)
                    .id(book.getId())
                    .title(book.getTitle())
                    .coverUrl(book.getCoverUrl())
                    .authorId(book.getAuthorId())
                    .authorName(book.getAuthorId() != null ? authors.get(book.getAuthorId()) : null)
                    .publicationYear(book.getPublicationYear())
                    .uniqueReaders(entry.getValue())
                    .build());
        }
        if (items.isEmpty()) {
            return null;
        }
        RankedShelfDto shelf = RankedShelfDto.builder()
                .kind(kind)
                .title(title)
                .sourceName("OLDB")
                .rankingMethod(method)
                .periodStart(start)
                .periodEnd(end)
                .items(items)
                .build();
        statsService.attachShelf(shelf);
        return shelf;
    }
}
