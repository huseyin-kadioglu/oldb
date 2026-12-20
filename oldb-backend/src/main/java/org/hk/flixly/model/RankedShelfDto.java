package org.hk.flixly.model;

import lombok.*;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class RankedShelfDto {
    /** BESTSELLER or MOST_READ */
    private String kind;
    /** WEEKLY / MONTHLY / THIS_MONTH / THIS_YEAR */
    private String period;
    private Long listId;
    private String title;
    private String sourceName;
    private String sourceUrl;
    /** MANUAL_CURATED for admin-entered bestseller lists; COMMUNITY_ACTIVITY for OLDB most-read. */
    private String rankingMethod;
    /** SINGLE or MULTI when a bestseller source names more than one sales channel. */
    private String sourceKind;
    private LocalDate periodStart;
    private LocalDate periodEnd;
    private LocalDateTime updatedAt;
    @Builder.Default
    private List<RankedBookDto> items = new ArrayList<>();
}
