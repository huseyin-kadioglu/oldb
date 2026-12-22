package org.hk.flixly.model;

import lombok.Builder;
import lombok.Getter;

import java.time.LocalDateTime;
import java.util.List;

@Getter
@Builder
public class GroupedActivityDto {
    private String id;
    private Long userId;
    private String username;
    private String avatarUrl;
    private String type;
    private LocalDateTime occurredAt;
    private int bookCount;
    private List<FeaturedBookDto> books;
    private Double rating;
    private String comment;
    private boolean spoiler;
}
