package org.hk.flixly.model;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class ContentReportDto {
    private Long id;
    private String targetType;
    private Long targetId;
    private Long reportedUserId;
    private String reportedUsername;
    private String reason;
    private String reasonLabel;
    private String details;
    private String status;
    private String contentSnapshot;
    private String contentContext;
    private Long relatedBookId;
    private String relatedBookTitle;
    private LocalDateTime createdAt;
    private Long resolvedByUserId;
    private String resolvedByUsername;
    private LocalDateTime resolvedAt;
    private String resolutionNote;
    /** Present only for staff list responses — never exposed to reported party */
    private Long reporterId;
    private String reporterUsername;
}
