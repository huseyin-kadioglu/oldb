package org.hk.flixly.service;

import org.hk.flixly.model.entity.UserLoginDayEntity;
import org.hk.flixly.repository.UserLoginDayRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.List;

/**
 * Uygulamaya giriş günleri. Okuma serisinden bağımsızdır.
 * Aynı takvim günündeki tekrarlar tek gün sayılır; seri bozulunca
 * daha önce kazanılmış rozetler silinmez.
 */
@Service
public class LoginStreakService {

    private final UserLoginDayRepository loginDayRepository;

    public LoginStreakService(UserLoginDayRepository loginDayRepository) {
        this.loginDayRepository = loginDayRepository;
    }

    @Transactional
    public int recordToday(Long userId) {
        if (userId == null) {
            return 0;
        }
        LocalDate today = LocalDate.now();
        if (!loginDayRepository.existsByUserIdAndLoginDate(userId, today)) {
            loginDayRepository.save(UserLoginDayEntity.builder()
                    .userId(userId)
                    .loginDate(today)
                    .build());
        }
        return currentStreak(userId);
    }

    @Transactional(readOnly = true)
    public int currentStreak(Long userId) {
        if (userId == null) {
            return 0;
        }
        List<LocalDate> dates = loginDayRepository.findDatesDesc(userId);
        if (dates.isEmpty()) {
            return 0;
        }
        LocalDate latest = dates.get(0);
        LocalDate today = LocalDate.now();
        if (latest.isBefore(today.minusDays(1))) {
            return 0;
        }
        int streak = 0;
        LocalDate expected = latest;
        for (LocalDate date : dates) {
            if (date.equals(expected)) {
                streak++;
                expected = expected.minusDays(1);
            } else if (date.isBefore(expected)) {
                break;
            }
        }
        return streak;
    }
}
