package org.hk.flixly.service;

import org.hk.flixly.model.DailyReadCheckinDto;
import org.hk.flixly.model.UserEntity;
import org.hk.flixly.model.entity.UserDailyReadCheckinEntity;
import org.hk.flixly.repository.UserDailyReadCheckinRepository;
import org.hk.flixly.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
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
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class DailyReadCheckinServiceTest {

    @Mock UserDailyReadCheckinRepository checkinRepository;
    @Mock UserRepository userRepository;
    @Mock UserDetails userDetails;

    DailyReadCheckinService service;
    UserEntity user;
    LocalDate today;

    @BeforeEach
    void setUp() {
        service = new DailyReadCheckinService(checkinRepository, userRepository);
        user = new UserEntity();
        user.setId(7L);
        user.setEmail("reader@oldb.local");
        today = LocalDate.now();
        when(userDetails.getUsername()).thenReturn("reader@oldb.local");
        when(userRepository.findByEmail("reader@oldb.local")).thenReturn(Optional.of(user));
    }

    @Test
    void firstCheckinStartsStreakAtOne() {
        when(checkinRepository.existsByUserIdAndCheckinDate(7L, today)).thenReturn(false);
        when(checkinRepository.findByUserIdAndCheckinDateGreaterThanEqualOrderByCheckinDateDesc(eq(7L), any()))
                .thenReturn(List.of(row(today)));

        DailyReadCheckinDto dto = service.setToday(userDetails, today.toString(), true);

        assertTrue(dto.isCheckedInToday());
        assertEquals(1, dto.getReadingStreak());
        verify(checkinRepository).save(any());
    }

    @Test
    void consecutiveDaysIncreaseStreak() {
        when(checkinRepository.existsByUserIdAndCheckinDate(7L, today)).thenReturn(true);
        when(checkinRepository.findByUserIdAndCheckinDateGreaterThanEqualOrderByCheckinDateDesc(eq(7L), any()))
                .thenReturn(List.of(row(today), row(today.minusDays(1)), row(today.minusDays(2))));

        DailyReadCheckinDto dto = service.getStatus(userDetails, today.toString());

        assertEquals(3, dto.getReadingStreak());
    }

    @Test
    void gapBreaksStreak() {
        when(checkinRepository.existsByUserIdAndCheckinDate(7L, today)).thenReturn(false);
        when(checkinRepository.findByUserIdAndCheckinDateGreaterThanEqualOrderByCheckinDateDesc(eq(7L), any()))
                .thenReturn(List.of(row(today.minusDays(2))));

        DailyReadCheckinDto dto = service.getStatus(userDetails, today.toString());

        assertEquals(0, dto.getReadingStreak());
    }

    @Test
    void uncheckingTodayFallsBackToYesterdayChain() {
        UserDailyReadCheckinEntity todayRow = row(today);
        when(checkinRepository.findByUserIdAndCheckinDate(7L, today)).thenReturn(Optional.of(todayRow));
        when(checkinRepository.findByUserIdAndCheckinDateGreaterThanEqualOrderByCheckinDateDesc(eq(7L), any()))
                .thenReturn(List.of(row(today.minusDays(1)), row(today.minusDays(2))));

        DailyReadCheckinDto dto = service.setToday(userDetails, today.toString(), false);

        assertFalse(dto.isCheckedInToday());
        assertEquals(2, dto.getReadingStreak());
        verify(checkinRepository).delete(todayRow);
    }

    @Test
    void rejectsDateOutsideYesterdayTodayTomorrow() {
        assertThrows(IllegalArgumentException.class,
                () -> service.getStatus(userDetails, today.minusDays(2).toString()));
        verify(checkinRepository, never()).existsByUserIdAndCheckinDate(any(), any());
    }

    @Test
    void rejectsInvalidDateFormat() {
        assertThrows(IllegalArgumentException.class,
                () -> service.setToday(userDetails, "21-12-2026", true));
    }

    private static UserDailyReadCheckinEntity row(LocalDate date) {
        return UserDailyReadCheckinEntity.builder()
                .userId(7L)
                .checkinDate(date)
                .build();
    }
}
