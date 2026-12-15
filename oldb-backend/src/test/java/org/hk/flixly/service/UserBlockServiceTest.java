package org.hk.flixly.service;

import org.hk.flixly.model.UserEntity;
import org.hk.flixly.model.entity.UserBlockEntity;
import org.hk.flixly.repository.UserBlockRepository;
import org.hk.flixly.repository.UserFollowRepository;
import org.hk.flixly.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class UserBlockServiceTest {

    @Mock UserBlockRepository blockRepository;
    @Mock UserFollowRepository followRepository;
    @Mock UserRepository userRepository;

    UserBlockService service;

    @BeforeEach
    void setUp() {
        service = new UserBlockService(blockRepository, followRepository, userRepository);
    }

    @Test
    void blockRemovesMutualFollowsAndDoesNotDuplicate() {
        UserEntity me = UserEntity.builder().id(1L).email("a@a.com").username("alice").build();
        UserEntity them = UserEntity.builder().id(2L).email("b@b.com").username("bob").build();
        when(userRepository.findByEmail("a@a.com")).thenReturn(Optional.of(me));
        when(userRepository.findByUsername("bob")).thenReturn(Optional.of(them));
        when(blockRepository.existsByBlockerIdAndBlockedId(1L, 2L)).thenReturn(false);

        service.block(me, "bob");

        ArgumentCaptor<UserBlockEntity> captor = ArgumentCaptor.forClass(UserBlockEntity.class);
        verify(blockRepository).save(captor.capture());
        assertTrue(captor.getValue().getBlockerId().equals(1L));
        assertTrue(captor.getValue().getBlockedId().equals(2L));
        verify(followRepository).deleteByFollowerIdAndFollowingId(1L, 2L);
        verify(followRepository).deleteByFollowerIdAndFollowingId(2L, 1L);
    }

    @Test
    void unblockDoesNotRestoreFollows() {
        UserEntity me = UserEntity.builder().id(1L).email("a@a.com").username("alice").build();
        UserEntity them = UserEntity.builder().id(2L).email("b@b.com").username("bob").build();
        when(userRepository.findByEmail("a@a.com")).thenReturn(Optional.of(me));
        when(userRepository.findByUsername("bob")).thenReturn(Optional.of(them));

        service.unblock(me, "bob");

        verify(blockRepository).deleteByBlockerIdAndBlockedId(1L, 2L);
        verify(followRepository, never()).save(any());
    }

    @Test
    void cannotBlockSelf() {
        UserEntity me = UserEntity.builder().id(1L).email("a@a.com").username("alice").build();
        when(userRepository.findByEmail("a@a.com")).thenReturn(Optional.of(me));
        when(userRepository.findByUsername("alice")).thenReturn(Optional.of(me));
        assertThrows(IllegalArgumentException.class, () -> service.block(me, "alice"));
    }
}
