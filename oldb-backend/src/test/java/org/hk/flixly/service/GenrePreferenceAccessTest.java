package org.hk.flixly.service;

import org.hk.flixly.model.UserEntity;
import org.hk.flixly.repository.BookRepository;
import org.hk.flixly.repository.UserBookMapRepository;
import org.hk.flixly.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.security.access.AccessDeniedException;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.*;

class GenrePreferenceAccessTest {
    private final UserRepository users = mock(UserRepository.class);
    private final UserBookMapRepository maps = mock(UserBookMapRepository.class);
    private final GenrePreferenceService service = new GenrePreferenceService(users, maps, mock(BookRepository.class));

    private UserEntity viewer(String role) {
        UserEntity viewer = mock(UserEntity.class);
        when(viewer.getUsername()).thenReturn("reader@example.org");
        when(viewer.getProfilName()).thenReturn("reader");
        when(viewer.getRole()).thenReturn(role);
        when(viewer.getId()).thenReturn(7L);
        when(users.findByEmail("reader@example.org")).thenReturn(Optional.of(viewer));
        return viewer;
    }

    @Test
    void deniesGuestsFreeAccountsAndOtherProfiles() {
        assertThrows(AccessDeniedException.class, () -> service.forUsername("reader", null));
        assertThrows(AccessDeniedException.class, () -> service.forUsername("reader", viewer("USER")));
        assertThrows(AccessDeniedException.class, () -> service.forUsername("other", viewer("PRO")));
        verifyNoInteractions(maps);
    }

    @ParameterizedTest
    @ValueSource(strings = {"PRO", "MODERATOR", "ADMIN"})
    void existingProPlanRolesCanAccessOwnData(String role) {
        service.forUsername("reader", viewer(role));
        verify(maps).findByUserId(7L);
    }
}
