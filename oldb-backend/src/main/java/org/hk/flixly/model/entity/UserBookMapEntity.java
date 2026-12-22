package org.hk.flixly.model.entity;

import jakarta.persistence.*;
import lombok.*;

import java.time.LocalDate;
import java.time.LocalDateTime;


@Entity
@Table(name = "user_book_map")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class UserBookMapEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private Long userId;
    private Long bookId;
    private String status; // READ, READLIST, LIBRARY, SHOPPING, LIKE, FAVOURITE
    /** LIBRARY durumunda: PHYSICAL veya PDF */
    private String libraryFormat;
    /** Okuma ilerlemesi (sayfa) — READLIST / devam eden okumalar */
    private Integer currentPage;
    /** İlk anlamlı READLIST ilerlemesi — bitirme onayında varsayılan başlangıç */
    private LocalDate readingStartedAt;

    private LocalDateTime updatedAt;

    /** İlk ekleme anı. Sonraki güncellemeler bu alanı değiştirmez. Eski satırlarda boş kalabilir. */
    private LocalDateTime createdAt;

    @PrePersist
    void onCreate() {
        LocalDateTime now = LocalDateTime.now();
        if (createdAt == null) {
            createdAt = now;
        }
        if (updatedAt == null) {
            updatedAt = now;
        }
    }

    @PreUpdate
    void onUpdate() {
        updatedAt = LocalDateTime.now();
    }
}