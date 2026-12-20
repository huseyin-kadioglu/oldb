package org.hk.flixly.service;

import org.hk.flixly.model.ShoppingBulkRequest;
import org.hk.flixly.model.ShoppingBulkResultDto;
import org.hk.flixly.model.UserEntity;
import org.hk.flixly.model.entity.UserActivityEntity;
import org.hk.flixly.model.entity.UserBookMapEntity;
import org.hk.flixly.model.enums.BookActivityStatus;
import org.hk.flixly.repository.ActivityRepository;
import org.hk.flixly.repository.UserBookMapRepository;
import org.hk.flixly.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetails;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class UserActivityShoppingBulkTest {

    @Mock ActivityRepository activityRepository;
    @Mock UserRepository userRepository;
    @Mock UserBookMapRepository userBookMapRepository;
    @Mock NotificationService notificationService;
    @Mock GamificationService gamificationService;

    UserActivityService service;
    UserDetails principal;
    UserEntity user;

    @BeforeEach
    void setUp() {
        service = new UserActivityService(
                activityRepository, userRepository, userBookMapRepository,
                notificationService, gamificationService);
        principal = User.withUsername("reader@oldb.test").password("x").roles("USER").build();
        user = new UserEntity();
        user.setId(7L);
        user.setEmail("reader@oldb.test");
        when(userRepository.findByEmail("reader@oldb.test")).thenReturn(Optional.of(user));
    }

    @Test
    void transferAddsLibraryRemovesShoppingWithoutTouchingRead() {
        long bookId = 30L;
        UserBookMapEntity shopping = map(bookId, BookActivityStatus.SHOPPING);
        when(userBookMapRepository.findByUserIdAndBookIdAndStatus(7L, bookId, BookActivityStatus.SHOPPING))
                .thenReturn(Optional.of(shopping))
                .thenReturn(Optional.of(shopping));
        when(userBookMapRepository.findByUserIdAndBookIdAndStatus(7L, bookId, BookActivityStatus.LIBRARY))
                .thenReturn(Optional.empty());
        when(userBookMapRepository.findByUserIdAndBookIdAndStatus(7L, bookId, BookActivityStatus.DROPPED))
                .thenReturn(Optional.empty());
        when(activityRepository.findByUserIdAndBookIdAndStatus(7L, bookId, BookActivityStatus.SHOPPING))
                .thenReturn(Optional.of(activity(bookId, BookActivityStatus.SHOPPING, LocalDate.of(2024, 1, 2))));
        when(activityRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));
        when(userBookMapRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        ShoppingBulkRequest req = new ShoppingBulkRequest();
        req.setOperation(UserActivityService.OP_TRANSFER_TO_LIBRARY);
        req.setBookIds(List.of(bookId));

        ShoppingBulkResultDto result = service.bulkShopping(req, principal);

        assertEquals(1, result.getTransferred().size());
        assertEquals(1, result.getRemovedFromShopping().size());
        assertTrue(result.getAlreadyInLibrary().isEmpty());

        ArgumentCaptor<UserActivityEntity> activityCap = ArgumentCaptor.forClass(UserActivityEntity.class);
        verify(activityRepository, times(1)).save(activityCap.capture());
        assertEquals(BookActivityStatus.LIBRARY, activityCap.getValue().getStatus());
        // READ activity never created/deleted for transfer
        verify(activityRepository, never())
                .findByUserIdAndBookIdAndStatus(eq(7L), eq(bookId), eq(BookActivityStatus.READ));
        verify(activityRepository).delete(any(UserActivityEntity.class));
    }

    @Test
    void transferAlreadyInLibraryOnlyRemovesShopping() {
        long bookId = 10L;
        UserBookMapEntity shopping = map(bookId, BookActivityStatus.SHOPPING);
        UserBookMapEntity library = map(bookId, BookActivityStatus.LIBRARY);
        when(userBookMapRepository.findByUserIdAndBookIdAndStatus(7L, bookId, BookActivityStatus.SHOPPING))
                .thenReturn(Optional.of(shopping))
                .thenReturn(Optional.of(shopping));
        when(userBookMapRepository.findByUserIdAndBookIdAndStatus(7L, bookId, BookActivityStatus.LIBRARY))
                .thenReturn(Optional.of(library));
        when(activityRepository.findByUserIdAndBookIdAndStatus(7L, bookId, BookActivityStatus.SHOPPING))
                .thenReturn(Optional.of(activity(bookId, BookActivityStatus.SHOPPING, null)));

        ShoppingBulkRequest req = new ShoppingBulkRequest();
        req.setOperation(UserActivityService.OP_TRANSFER_TO_LIBRARY);
        req.setBookIds(List.of(bookId));

        ShoppingBulkResultDto result = service.bulkShopping(req, principal);

        assertTrue(result.getTransferred().isEmpty());
        assertEquals(List.of(bookId), result.getAlreadyInLibrary());
        assertEquals(List.of(bookId), result.getRemovedFromShopping());
        verify(activityRepository, never()).save(any());
        verify(userBookMapRepository, never()).save(any());
    }

    @Test
    void transferIdempotentWhenNotOnShopping() {
        long bookId = 99L;
        when(userBookMapRepository.findByUserIdAndBookIdAndStatus(7L, bookId, BookActivityStatus.SHOPPING))
                .thenReturn(Optional.empty());

        ShoppingBulkRequest req = new ShoppingBulkRequest();
        req.setOperation(UserActivityService.OP_TRANSFER_TO_LIBRARY);
        req.setBookIds(List.of(bookId, bookId)); // dedupe

        ShoppingBulkResultDto result = service.bulkShopping(req, principal);

        assertEquals(1, result.getRequested());
        assertEquals(List.of(bookId), result.getSkipped());
        assertEquals(0, result.getSucceeded());
    }

    @Test
    void removeFromShoppingOnly() {
        long bookId = 12L;
        UserBookMapEntity shopping = map(bookId, BookActivityStatus.SHOPPING);
        when(userBookMapRepository.findByUserIdAndBookIdAndStatus(7L, bookId, BookActivityStatus.SHOPPING))
                .thenReturn(Optional.of(shopping));
        when(activityRepository.findByUserIdAndBookIdAndStatus(7L, bookId, BookActivityStatus.SHOPPING))
                .thenReturn(Optional.of(activity(bookId, BookActivityStatus.SHOPPING, null)));

        ShoppingBulkRequest req = new ShoppingBulkRequest();
        req.setOperation(UserActivityService.OP_REMOVE_FROM_SHOPPING);
        req.setBookIds(List.of(bookId));

        ShoppingBulkResultDto result = service.bulkShopping(req, principal);
        assertEquals(List.of(bookId), result.getRemovedFromShopping());
        assertFalse(result.getTransferred().contains(bookId));
        verify(activityRepository, never()).save(any());
    }

    @Test
    void invalidOperationRejected() {
        ShoppingBulkRequest req = new ShoppingBulkRequest();
        req.setOperation("BUY_NOW");
        req.setBookIds(List.of(1L));
        assertThrows(IllegalArgumentException.class, () -> service.bulkShopping(req, principal));
    }

    private static UserBookMapEntity map(long bookId, String status) {
        UserBookMapEntity m = new UserBookMapEntity();
        m.setId(bookId + 1000);
        m.setUserId(7L);
        m.setBookId(bookId);
        m.setStatus(status);
        return m;
    }

    private static UserActivityEntity activity(long bookId, String status, LocalDate readDate) {
        UserActivityEntity a = new UserActivityEntity();
        a.setId(bookId + 2000);
        a.setUserId(7L);
        a.setBookId(bookId);
        a.setStatus(status);
        a.setReadDate(readDate);
        a.setRating(4);
        a.setComment("keep me");
        return a;
    }
}
