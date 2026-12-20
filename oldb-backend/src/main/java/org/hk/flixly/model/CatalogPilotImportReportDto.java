package org.hk.flixly.model;

import lombok.*;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class CatalogPilotImportReportDto {
    private Long runId;
    private String mode;
    private String status;
    private int seedSize;
    private int createdNew;
    private int matched;
    private int wouldUpdate;
    private int ambiguous;
    private int invalid;
    private int authorsCreated;
    private int protectedUserLinkedBooks;
    @Builder.Default
    private Map<String, Integer> byCategory = new LinkedHashMap<>();
    @Builder.Default
    private List<Row> rows = new ArrayList<>();

    @Getter
    @Setter
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class Row {
        private String title;
        private String authorName;
        private String category;
        private String disposition;
        private String confidence;
        private String reason;
        private Long matchedBookId;
        private boolean userLinked;
        private List<Long> ambiguousBookIds;
        private String note;
    }
}
