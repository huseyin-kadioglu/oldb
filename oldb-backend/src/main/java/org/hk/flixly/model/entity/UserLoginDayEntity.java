package org.hk.flixly.model.entity;

import jakarta.persistence.*;
import lombok.*;

import java.time.LocalDate;

@Entity
@Table(name = "user_login_days", uniqueConstraints = {
        @UniqueConstraint(name = "uk_user_login_day", columnNames = {"userId", "loginDate"})
}, indexes = {
        @Index(name = "idx_user_login_day_user", columnList = "userId")
})
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class UserLoginDayEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private Long userId;

    @Column(nullable = false)
    private LocalDate loginDate;

    @Column(name = "open_count", nullable = false)
    @Builder.Default
    private Integer openCount = 1;
}
