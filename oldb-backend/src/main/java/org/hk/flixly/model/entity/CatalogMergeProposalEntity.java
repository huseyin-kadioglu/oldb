package org.hk.flixly.model.entity;

import jakarta.persistence.*;
import lombok.*;

@Entity
@Table(name = "catalog_merge_proposals")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class CatalogMergeProposalEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "source_book_id", nullable = false)
    private Long sourceBookId;

    @Column(name = "target_book_id", nullable = false)
    private Long targetBookId;

    @Column(nullable = false, length = 64)
    private String reason;

    @Column(nullable = false, length = 16)
    private String confidence;

    @Column(columnDefinition = "TEXT")
    private String evidence;

    @Column(nullable = false, length = 32)
    @Builder.Default
    private String status = "PENDING";

    @Column(name = "created_at")
    private java.time.LocalDateTime createdAt;

    @Column(name = "resolved_at")
    private java.time.LocalDateTime resolvedAt;

    @Column(name = "resolved_by", length = 64)
    private String resolvedBy;

    @PrePersist
    void onCreate() {
        if (createdAt == null) {
            createdAt = java.time.LocalDateTime.now();
        }
        if (status == null) {
            status = "PENDING";
        }
    }
}
