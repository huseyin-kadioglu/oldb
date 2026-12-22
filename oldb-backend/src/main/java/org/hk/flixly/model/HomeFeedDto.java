package org.hk.flixly.model;

import lombok.*;

import java.util.ArrayList;
import java.util.List;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class HomeFeedDto {
    @Builder.Default
    private List<CommunityBookDto> stoaPicks = new ArrayList<>();

    @Builder.Default
    private List<CommunityBookDto> newReleases = new ArrayList<>();

    /** Most discussed books (comments + reviews) in the recent window. */
    @Builder.Default
    private List<CommunityBookDto> discussed = new ArrayList<>();

    /** All-time most completed/read books. */
    @Builder.Default
    private List<CommunityBookDto> allTimeMostRead = new ArrayList<>();

    /** Curated external bestsellers (published only). Null/empty when unpublished. */
    private RankedShelfDto bestsellersWeekly;
    private RankedShelfDto bestsellersMonthly;

    /** OLDB-native most-read (hidden when insufficient unique readers). */
    private RankedShelfDto mostReadThisWeek;
    private RankedShelfDto mostReadThisMonth;
    private RankedShelfDto mostReadThisYear;
    private RankedShelfDto mostReadAllTime;
    private RankedShelfDto currentlyReading;
    private RankedShelfDto libraryEssentials;
    private RankedShelfDto mostFavourited;
    private RankedShelfDto readersRadar;
    private RankedShelfDto topRated;

    /** This month's top liked reviews/comments (cover + text). */
    @Builder.Default
    private List<CommunityReviewDto> popularReviews = new ArrayList<>();

    private CommunityStatsDto communityStats;

    /** Personalized rails — empty when guest or insufficient reading history. */
    @Builder.Default
    private List<CommunityBookDto> fromMostReadAuthor = new ArrayList<>();

    /** Display name for fromMostReadAuthor section, e.g. author name. */
    private String mostReadAuthorName;

    private Long mostReadAuthorId;

    @Builder.Default
    private List<CommunityBookDto> fromFavoriteGenres = new ArrayList<>();

    /** Top genre label used for fromFavoriteGenres section. */
    private String favoriteGenreLabel;

    @Builder.Default
    private List<CommunityBookDto> becauseYouRead = new ArrayList<>();

    /** Published in-window editorial shelves. Distinct from ranked bestsellers. */
    @Builder.Default
    private List<EditorialShelfDto> editorialShelves = new ArrayList<>();
}
