package org.hk.flixly.model;

import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter
@AllArgsConstructor
@NoArgsConstructor
public class LoginResponse {

    /** Short-lived JWT access token. */
    private String token;
    private String username;
    private long expiresIn;
    /** Opaque refresh token (shown once; stored hashed server-side). */
    private String refreshToken;
    private long refreshExpiresIn;
    private String profileName;
    private String role;
    /** EMAIL | GOOGLE | APPLE */
    private String authProvider;
    private String avatarUrl;
    private int contributionPoint;
    /** True when a new social identity must pick a unique username first. */
    private boolean needsUsername;
    /** Short-lived token used to finish social registration. */
    private String registrationToken;
    private String suggestedName;
    private String email;
}