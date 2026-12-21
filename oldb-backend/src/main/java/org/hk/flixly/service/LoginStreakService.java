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
 * daha önce kazanılmış rozetler silinmez. openCount her açılışı tutar.
 */
@Service
public class LoginStreakService {

    private final UserLoginDayRepository loginDayRepository;

    public LoginStreakService(UserLoginDayRepository loginDayRepository) {
        this.loginDayRepository = loginDayRepository;
    }

    @Transactional
    public int recordToday(Long userId) {
        return recordToday(userId, null);
    }

    @Transactional
    public int recordToday(Long userId, String clientDate) {
        if (userId == null) {
            return 0;
        }
        LocalDate today = DailyReadCheckinService.parseClientDate(clientDate);
        UserLoginDayEntity existing = loginDayRepository
                .findByUserIdAndLoginDate(userId, today)
                .orElse(null);
        if (existing == null) {
            loginDayRepository.save(UserLoginDayEntity.builder()
                    .userId(userId)
                    .loginDate(today)
                    .openCount(1)
                    .build());
        } else {
            int next = existing.getOpenCount() == null ? 1 : existing.getOpenCount() + 1;
            existing.setOpenCount(next);
            loginDayRepository.save(existing);
        }
        return currentStreak(userId, today);
    }

    @Transactional(readOnly = true)
    public int currentStreak(Long userId) {
        return currentStreak(userId, LocalDate.now());
    }

    @Transactional(readOnly = true)
    public int currentStreak(Long userId, String clientDate) {
        return currentStreak(userId, DailyReadCheckinService.parseClientDate(clientDate));
    }

    @Transactional(readOnly = true)
    public int currentStreak(Long userId, LocalDate today) {
        if (userId == null) {
            return 0;
        }
        List<LocalDate> dates = loginDayRepository.findDatesDesc(userId);
        if (dates.isEmpty()) {
            return 0;
        }
        LocalDate cursor = today;
        if (!dates.contains(cursor)) {
            cursor = cursor.minusDays(1);
            if (!dates.contains(cursor)) {
                return 0;
            }
        }
        int streak = 0;
        for (LocalDate date : dates) {
            if (date.equals(cursor)) {
                streak++;
                cursor = cursor.minusDays(1);
            } else if (date.isBefore(cursor)) {
                break;
            }
        }
        return streak;
    }
}
