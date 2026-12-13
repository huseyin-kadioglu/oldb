package org.hk.flixly.model;

import lombok.Builder;
import lombok.Getter;

@Getter
@Builder
public class FeaturedBookDto {
    private Long id;
    private String title;
    private String authorName;
    private String coverUrl;
}
