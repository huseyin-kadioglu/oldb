package org.hk.flixly.model.entity;

import jakarta.persistence.*;
import lombok.*;

import java.time.Instant;
import java.util.UUID;

/**
 * Best-effort queue when Apple token revoke fails during account deletion.
 * Does not block deletion; can be retried later without user PII beyond the encrypted token.
 */
@Entity
@Table(name = "pending_apple_revokes")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class PendingAppleRevokeEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(nullable = false, length = 191)
    private String providerSubject;

    @Column(nullable = false, length = 2000)
    private String encryptedRefreshToken;

    @Column(nullable = false)
    private Instant createdAt;

    private Instant lastAttemptAt;

    @Column(nullable = false)
    @Builder.Default
    private int attemptCount = 0;

    private String lastError;
}
