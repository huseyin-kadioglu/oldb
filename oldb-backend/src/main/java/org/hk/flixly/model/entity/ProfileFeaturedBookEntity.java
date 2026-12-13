package org.hk.flixly.model.entity;

import jakarta.persistence.*;
import lombok.*;

@Entity
@Table(name = "profile_featured_books", uniqueConstraints = {
        @UniqueConstraint(name = "uk_profile_featured_book", columnNames = {"userId", "bookId"})
}, indexes = {
        @Index(name = "idx_profile_featured_user", columnList = "userId")
})
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class ProfileFeaturedBookEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private Long userId;

    @Column(nullable = false)
    private Long bookId;

    /** 0-based display order on the profile. */
    @Column(nullable = false)
    private int position = 0;
}
