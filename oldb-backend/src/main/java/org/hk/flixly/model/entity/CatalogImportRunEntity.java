package org.hk.flixly.model.entity;

import jakarta.persistence.*;
import lombok.*;

@Entity
@Table(name = "catalog_import_runs")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class CatalogImportRunEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 16)
    private String mode;

    @Column(nullable = false, length = 32)
    private String status;

    @Column(nullable = false, length = 32)
    private String source;

    @Column(name = "created_new", nullable = false)
    @Builder.Default
    private int createdNew = 0;

    @Column(nullable = false)
    @Builder.Default
    private int matched = 0;

    @Column(name = "would_update", nullable = false)
    @Builder.Default
    private int wouldUpdate = 0;

    @Column(nullable = false)
    @Builder.Default
    private int ambiguous = 0;

    @Column(name = "invalid_count", nullable = false)
    @Builder.Default
    private int invalidCount = 0;

    @Column(name = "report_json", columnDefinition = "TEXT")
    private String reportJson;

    @Column(name = "created_by", length = 64)
    private String createdBy;

    @Column(name = "created_at")
    private java.time.LocalDateTime createdAt;

    @PrePersist
    void onCreate() {
        if (createdAt == null) {
            createdAt = java.time.LocalDateTime.now();
        }
    }
}
