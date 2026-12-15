package org.hk.flixly.service;

import org.hk.flixly.model.UserEntity;
import org.hk.flixly.model.entity.CommentEntity;
import org.hk.flixly.repository.ActivityRepository;
import org.hk.flixly.repository.AuthorRepository;
import org.hk.flixly.repository.BookRepository;
import org.hk.flixly.repository.CommentLikeRepository;
import org.hk.flixly.repository.CommentRepository;
import org.hk.flixly.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class CommentServiceOwnershipTest {

    @Mock CommentRepository commentRepository;
    @Mock CommentLikeRepository commentLikeRepository;
    @Mock UserRepository userRepository;
    @Mock BookRepository bookRepository;
    @Mock AuthorRepository authorRepository;
    @Mock ActivityRepository activityRepository;
    @Mock NotificationService notificationService;
    @Mock GamificationService gamificationService;
    @Mock UserBlockService userBlockService;
    @Mock ContentFilter contentFilter;

    private CommentService commentService;

    @BeforeEach
    void setUp() {
        commentService = new CommentService(
                commentRepository,
                commentLikeRepository,
                userRepository,
                bookRepository,
                authorRepository,
                activityRepository,
                notificationService,
                gamificationService,
                userBlockService,
                contentFilter
        );
    }

    @Test
    void ownerCanDeleteOwnComment() {
        UserEntity owner = user(10L, "USER");
        CommentEntity comment = comment(99L, 10L);
        when(userRepository.findByEmail("owner@example.com")).thenReturn(Optional.of(owner));
        when(commentRepository.findById(99L)).thenReturn(Optional.of(comment));

        assertDoesNotThrow(() -> commentService.delete(99L, owner));
        verify(commentRepository).delete(comment);
    }

    @Test
    void otherUserCannotDeleteComment() {
        UserEntity other = user(11L, "USER");
        CommentEntity comment = comment(99L, 10L);
        when(userRepository.findByEmail("other@example.com")).thenReturn(Optional.of(other));
        when(commentRepository.findById(99L)).thenReturn(Optional.of(comment));

        assertThrows(IllegalArgumentException.class, () -> commentService.delete(99L, other));
        verify(commentRepository, never()).delete(comment);
    }

    @Test
    void staffCanDeleteAnyComment() {
        UserEntity mod = user(12L, "MODERATOR");
        CommentEntity comment = comment(99L, 10L);
        when(userRepository.findByEmail("mod@example.com")).thenReturn(Optional.of(mod));
        when(commentRepository.findById(99L)).thenReturn(Optional.of(comment));

        assertDoesNotThrow(() -> commentService.delete(99L, mod));
        verify(commentRepository).delete(comment);
    }

    private static UserEntity user(Long id, String role) {
        UserEntity user = new UserEntity();
        user.setId(id);
        user.setEmail(id == 10L ? "owner@example.com" : id == 11L ? "other@example.com" : "mod@example.com");
        user.setRole(role);
        return user;
    }

    private static CommentEntity comment(Long id, Long ownerId) {
        return CommentEntity.builder().id(id).userId(ownerId).build();
    }
}
