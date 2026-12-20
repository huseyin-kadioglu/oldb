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
public class EditorialShelfDto {
    private Long id;
    private String title;
    private String description;
    private int sortOrder;
    private LocalDate startsOn;
    private LocalDate endsOn;
    private String status;
    private String placement;
    private String collectionUrl;
    private String createdBy;
    private String updatedBy;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
    private int itemCount;
    @Builder.Default
    private List<EditorialShelfItemDto> items = new ArrayList<>();
    @Builder.Default
    private List<CommunityBookDto> books = new ArrayList<>();
}
