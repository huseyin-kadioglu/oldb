package org.hk.flixly.model;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * Public-safe user card for discovery surfaces.
 * Never includes email or other private credentials.
 */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class UserDiscoveryDto {
    private Long userId;
    private String username;
    private String profileName;
    private String avatarUrl;
    /** Whether the authenticated viewer follows this user. */
    private Boolean following;
    private Long followerCount;
}
