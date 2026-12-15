package org.hk.flixly.model;

import org.junit.jupiter.api.Test;
import org.springframework.security.core.GrantedAuthority;

import java.util.Set;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class UserEntityAuthoritiesTest {

    @Test
    void mapsStoredRolesToSpringAuthorities() {
        assertEquals(Set.of("ROLE_USER"), authorities(null));
        assertEquals(Set.of("ROLE_USER"), authorities("USER"));
        assertEquals(Set.of("ROLE_PRO"), authorities("PRO"));
        assertEquals(Set.of("ROLE_MODERATOR"), authorities("MODERATOR"));
        assertEquals(Set.of("ROLE_ADMIN"), authorities("ADMIN"));
        assertEquals(Set.of("ROLE_ADMIN"), authorities("CEO"));
    }

    private Set<String> authorities(String role) {
        UserEntity user = new UserEntity();
        user.setRole(role);
        return user.getAuthorities().stream()
                .map(GrantedAuthority::getAuthority)
                .collect(Collectors.toSet());
    }

    @Test
    void alwaysExposesExactlyOneRoleAuthority() {
        UserEntity user = new UserEntity();
        user.setRole("MODERATOR");
        assertEquals(1, user.getAuthorities().size());
        assertTrue(user.getAuthorities().iterator().next().getAuthority().startsWith("ROLE_"));
    }
}
