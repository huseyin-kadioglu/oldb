package org.hk.flixly.auth;

/**
 * Explicit public HTTP surface. Everything else requires authentication
 * (and often a role) via {@link SecurityConfiguration}.
 */
public final class SecurityPaths {

    private SecurityPaths() {}

    /** Auth endpoints that must remain anonymous. */
    public static final String[] AUTH_PUBLIC = {
            "/api/auth/signup",
            "/api/auth/login",
            "/api/auth/activate",
            "/api/auth/resend-activation",
            "/api/auth/refresh",
            "/api/auth/logout",
            "/api/auth/forgot-password",
            "/api/auth/reset-password",
            "/api/auth/providers",
            "/api/auth/social"
    };

    /** Read-only catalog / discovery surfaces. */
    public static final String[] PUBLIC_GET = {
            "/books/**",
            "/authors/**",
            "/search/**",
            "/community/**",
            "/home",
            "/home/**",
            "/discover/**",
            "/rankings/**",
            "/gamification/badges",
            "/gamification/badges/**",
            "/gamification/challenges",
            "/gamification/challenges/**",
            "/genres/**",
            "/uploads/**",
            "/comments",
            "/comments/**",
            // Public profile by username only — reserved self paths stay authenticated
            // (see SecurityConfiguration for /profile/, /profile/me/**, etc.).
            "/profile/*/list/*",
            "/profile/*/read-checkins",
            "/activity/recent",
            "/activity/follow/*/stats",
            "/activity/follow/*/followers",
            "/activity/follow/*/following",
            "/actuator/health",
            "/actuator/info"
    };

    /**
     * GET /profile/{username} is public, but reserved first-segments must not be.
     * Matched in {@link SecurityConfiguration} after denying reserved paths.
     */
    public static final String[] PUBLIC_PROFILE_GET = {
            "/profile/*"
    };
}
