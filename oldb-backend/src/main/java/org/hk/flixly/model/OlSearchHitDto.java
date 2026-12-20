package org.hk.flixly.model;

import lombok.Builder;
import lombok.Value;

@Value
@Builder
public class OlSearchHitDto {
    String workKey;
    String title;
    String authorName;
    Integer year;
    String coverUrl;
    String isbn;
    boolean alreadyInCatalog;
    Long existingBookId;
}
