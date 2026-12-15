package org.hk.flixly.auth;

import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SecurityPathsTest {

    @Test
    void publicWhitelistDoesNotExposeAdminOrMail() {
        Set<String> publicPaths = new HashSet<>();
        publicPaths.addAll(Arrays.asList(SecurityPaths.AUTH_PUBLIC));
        publicPaths.addAll(Arrays.asList(SecurityPaths.PUBLIC_GET));

        assertFalse(publicPaths.stream().anyMatch(p -> p.startsWith("/admin")));
        assertFalse(publicPaths.stream().anyMatch(p -> p.contains("send-email")));
        assertFalse(publicPaths.contains("/profile/"));
        assertTrue(publicPaths.contains("/api/auth/login"));
        assertTrue(publicPaths.contains("/api/auth/refresh"));
        assertTrue(publicPaths.contains("/api/auth/forgot-password"));
        assertTrue(publicPaths.contains("/api/auth/reset-password"));
        assertTrue(publicPaths.contains("/api/auth/resend-activation"));
        assertTrue(publicPaths.contains("/books/**"));
        assertTrue(java.util.Arrays.asList(SecurityPaths.PUBLIC_PROFILE_GET).contains("/profile/*"));
    }
}
