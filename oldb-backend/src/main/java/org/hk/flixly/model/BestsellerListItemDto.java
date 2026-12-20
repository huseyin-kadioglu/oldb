package org.hk.flixly.model;

import lombok.*;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class BestsellerListItemDto {
    private Long bookId;
    private int rank;
    private String title;
    private String authorName;
    private String coverUrl;
    private boolean missing;
}
