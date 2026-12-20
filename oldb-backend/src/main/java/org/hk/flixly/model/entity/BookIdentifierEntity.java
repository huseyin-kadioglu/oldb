package org.hk.flixly.model.entity;

import jakarta.persistence.*;
import lombok.*;

@Entity
@Table(name = "book_identifiers", uniqueConstraints = {
        @UniqueConstraint(name = "uq_book_identifiers_type_value", columnNames = {"id_type", "id_value"})
})
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class BookIdentifierEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "book_id", nullable = false)
    private Long bookId;

    @Column(name = "id_type", nullable = false, length = 32)
    private String idType;

    @Column(name = "id_value", nullable = false, length = 64)
    private String idValue;

    @Column(nullable = false)
    @Builder.Default
    private boolean preferred = false;

    @Column(name = "created_at")
    private java.time.LocalDateTime createdAt;

    @PrePersist
    void onCreate() {
        if (createdAt == null) {
            createdAt = java.time.LocalDateTime.now();
        }
    }
}
