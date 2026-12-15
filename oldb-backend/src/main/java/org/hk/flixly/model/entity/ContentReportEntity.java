package org.hk.flixly.model.entity;

import jakarta.persistence.*;
import lombok.*;

import java.time.LocalDateTime;

@Entity
@Table(name = "content_reports", indexes = {
        @Index(name = "idx_content_reports_status", columnList = "status,createdAt"),
        @Index(name = "idx_content_reports_target", columnList = "targetType,targetId"),
        @Index(name = "idx_content_reports_reporter", columnList = "reporterId")
}, uniqueConstraints = {
        @UniqueConstraint(
                name = "uk_content_reports_active",
                columnNames = {"reporterId", "targetType", "targetId", "activeKey"}
        )
})
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class ContentReportEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private Long reporterId;

    /** COMMENT | USER */
    @Column(nullable = false, length = 16)
    private String targetType;

    @Column(nullable = false)
    private Long targetId;

    /** Snapshot of reported user (comment author or profile owner). */
    private Long reportedUserId;

    @Column(nullable = false, length = 32)
    private String reason;

    @Column(length = 500)
    private String details;

    /** PENDING | REJECTED | RESOLVED | CONTENT_REMOVED */
    @Column(nullable = false, length = 32)
    private String status;

    /**
     * Dedup helper: "PENDING" while open, otherwise report id so history can repeat.
     */
    @Column(nullable = false, length = 32)
    private String activeKey;

    private Long resolvedByUserId;

    private LocalDateTime resolvedAt;

    @Column(length = 500)
    private String resolutionNote;

    /** Snapshot fields for moderator UI */
    @Column(length = 64)
    private String reportedUsername;

    @Column(length = 2000)
    private String contentSnapshot;

    @Column(length = 32)
    private String contentContext;

    private Long relatedBookId;

    @Column(length = 255)
    private String relatedBookTitle;

    @Column(nullable = false)
    private LocalDateTime createdAt;

    @PrePersist
    void onCreate() {
        createdAt = LocalDateTime.now();
        if (status == null) {
            status = "PENDING";
        }
        if (activeKey == null) {
            activeKey = "PENDING";
        }
    }
}
