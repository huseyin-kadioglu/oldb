package org.hk.flixly.model;

import lombok.*;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class RankedBookDto {
    private int rank;
    private Long id;
    private String title;
    private String coverUrl;
    private Long authorId;
    private String authorName;
    private Integer publicationYear;
    /** Unique readers in ranking window (most-read only). */
    private Long uniqueReaders;
    private long readCount;
    private long libraryCount;
    private long likeCount;
    private long currentlyReadingCount;
    private long favoriteCount;
}
