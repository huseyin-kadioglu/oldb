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
public class BestsellerListDto {
    private Long id;
    private String listType;
    private String title;
    private String sourceName;
    private String sourceUrl;
    private LocalDate periodStart;
    private LocalDate periodEnd;
    private String status;
    private String createdBy;
    private String updatedBy;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
    private int itemCount;
    @Builder.Default
    private List<BestsellerListItemDto> items = new ArrayList<>();
    @Builder.Default
    private List<Long> missingBookIds = new ArrayList<>();
}
