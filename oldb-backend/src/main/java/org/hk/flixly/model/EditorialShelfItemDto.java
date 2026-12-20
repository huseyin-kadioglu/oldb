package org.hk.flixly.model;

import lombok.*;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class EditorialShelfItemDto {
    private Long id;
    private Long bookId;
    private int position;
    private String title;
    private String authorName;
    private String coverUrl;
}
