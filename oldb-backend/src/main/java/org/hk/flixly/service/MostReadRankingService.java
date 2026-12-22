package org.hk.flixly.service;

import org.hk.flixly.model.RankedBookDto;
import org.hk.flixly.model.RankedShelfDto;
import org.hk.flixly.model.entity.AuthorEntity;
import org.hk.flixly.model.entity.BookEntity;
import org.hk.flixly.repository.ActivityRepository;
import org.hk.flixly.repository.AuthorRepository;
import org.hk.flixly.repository.BookRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * OLDB-native most-read rankings from user_activity.
 * Independent from curated bestseller lists.
 * Uses DISTINCT (user_id, book_id) so repeated status flips do not inflate ranks.
 */
@Service
public class MostReadRankingService {

    public static final String PERIOD_THIS_WEEK = "THIS_WEEK";
    public static final String PERIOD_THIS_MONTH = "THIS_MONTH";
    public static final String PERIOD_THIS_YEAR = "THIS_YEAR";
    public static final String PERIOD_ALL_TIME = "ALL_TIME";

    private final ActivityRepository activityRepository;
    private final BookRepository bookRepository;
    private final AuthorRepository authorRepository;
    private final BookCommunityStatsService statsService;

    @Value("${catalog.rankings.most-read.min-books:3}")
    private int minBooks;

    @Value("${catalog.rankings.most-read.min-top-readers:2}")
    private int minTopReaders;

    @Value("${catalog.rankings.most-read.limit:20}")
    private int limit;

    public MostReadRankingService(
            ActivityRepository activityRepository,
            BookRepository bookRepository,
            AuthorRepository authorRepository,
            BookCommunityStatsService statsService) {
        this.activityRepository = activityRepository;
        this.bookRepository = bookRepository;
        this.authorRepository = authorRepository;
        this.statsService = statsService;
    }

    public RankedShelfDto thisWeek() {
        LocalDate end = LocalDate.now();
        LocalDate start = end.minusDays(6);
        return build(PERIOD_THIS_WEEK, "Bu hafta en çok okunanlar", start, end, false);
    }

    public RankedShelfDto thisMonth() {
        LocalDate start = LocalDate.now().withDayOfMonth(1);
        return build(PERIOD_THIS_MONTH, "Bu ay en çok okunanlar", start, LocalDate.now(), true);
    }

    public RankedShelfDto thisYear() {
        LocalDate start = LocalDate.now().withDayOfYear(1);
        return build(PERIOD_THIS_YEAR, "Bu yıl en çok okunanlar", start, LocalDate.now(), true);
    }

    public RankedShelfDto allTime() {
        return build(PERIOD_ALL_TIME, "Tüm zamanların en çok okunanları", null, null, false);
    }

    private RankedShelfDto build(String period, String title, LocalDate from, LocalDate to, boolean gated) {
        List<Object[]> rows = PERIOD_ALL_TIME.equals(period)
                ? activityRepository.findMostReadBookIdsAllTime(limit)
                : activityRepository.findMostReadBookIdsSince(from, limit);
        if (rows == null || rows.isEmpty()) {
            return null;
        }

        List<RankedBookDto> items = new ArrayList<>();
        Set<Long> bookIds = rows.stream()
                .map(r -> ((Number) r[0]).longValue())
                .collect(Collectors.toSet());
        Map<Long, BookEntity> books = bookRepository.findAllById(bookIds).stream()
                .collect(Collectors.toMap(BookEntity::getId, b -> b));
        Set<Long> authorIds = books.values().stream()
                .map(BookEntity::getAuthorId)
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());
        Map<Long, String> authors = authorRepository.findAllById(authorIds).stream()
                .collect(Collectors.toMap(AuthorEntity::getId, AuthorEntity::getName));

        int rank = 1;
        for (Object[] row : rows) {
            Long bookId = ((Number) row[0]).longValue();
            long uniqueReaders = ((Number) row[1]).longValue();
            BookEntity book = books.get(bookId);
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
                    .uniqueReaders(uniqueReaders)
                    .build());
        }

        if (items.isEmpty()) {
            return null;
        }
        if (gated && items.size() < minBooks) {
            return null;
        }
        if (gated && (items.get(0).getUniqueReaders() == null
                || items.get(0).getUniqueReaders() < minTopReaders)) {
            return null;
        }

        RankedShelfDto shelf = RankedShelfDto.builder()
                .kind("MOST_READ")
                .period(period)
                .title(title)
                .sourceName("OLDB")
                .rankingMethod("COMMUNITY_ACTIVITY")
                .periodStart(from)
                .periodEnd(to)
                .items(items)
                .build();
        statsService.attachShelf(shelf);
        return shelf;
    }
}
