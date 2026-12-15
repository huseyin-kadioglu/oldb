package org.hk.flixly.model.entity;

import jakarta.persistence.*;
import lombok.*;

import java.time.Instant;
import java.util.UUID;

/**
 * Stores Apple authorization artifacts needed for future token revoke / account deletion.
 * Refresh tokens are AES-GCM encrypted — never stored as plaintext.
 */
@Entity
@Table(name = "apple_auth_credentials", indexes = {
        @Index(name = "idx_apple_auth_user", columnList = "userId"),
        @Index(name = "idx_apple_auth_subject", columnList = "providerSubject", unique = true)
})
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class AppleAuthCredentialEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(nullable = false)
    private Long userId;

    @Column(nullable = false, length = 191, unique = true)
    private String providerSubject;

    /** AES-GCM ciphertext (Base64) of Apple refresh token; null if encryption key not configured. */
    @Column(length = 2000)
    private String encryptedRefreshToken;

    @Column(nullable = false)
    private Instant updatedAt;

    @Column(nullable = false)
    private Instant createdAt;
}
