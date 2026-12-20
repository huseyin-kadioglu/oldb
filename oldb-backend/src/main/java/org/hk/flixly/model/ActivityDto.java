package org.hk.flixly.model;

import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDate;

@Getter
@Setter
@NoArgsConstructor
public class ActivityDto {
    private Long userId;
    private Long bookId;
    private Long authorId;
    private LocalDate startDate;
    private LocalDate readDate;
    private double rating;
    private String comment;
    private String status;
    private String actionType; // LIKE, READ, READLIST, LIBRARY
    private String action; // ADD, REMOVE
    /** LIBRARY durumunda: PHYSICAL veya PDF */
    private String libraryFormat;
    /** Okuma ilerlemesi (sayfa) */
    private Integer currentPage;
    /**
     * READLIST ayrımı (migration yok):
     * true  → Şu an okuyorum (readingStartedAt set edilir; sayfa 0 olabilir)
     * false → Okuyacağım (readingStartedAt temizlenir)
     * null  → mevcut davranış (sayfa &gt; 0 ise started)
     */
    private Boolean currentlyReading;
}
