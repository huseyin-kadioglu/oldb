package org.hk.flixly.service;

import org.hk.flixly.model.ActivityDto;
import org.hk.flixly.model.entity.UserBookMapEntity;
import org.hk.flixly.model.enums.BookActivityStatus;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Method;
import java.time.LocalDate;

import static org.junit.jupiter.api.Assertions.*;

class CurrentlyReadingFlagTest {

    @Test
    void currentlyReadingTrue_setsReadingStartedAtWithoutPage() throws Exception {
        UserBookMapEntity map = new UserBookMapEntity();
        map.setStatus(BookActivityStatus.READLIST);
        ActivityDto dto = new ActivityDto();
        dto.setCurrentlyReading(true);

        invokeApply(map, dto);

        assertNotNull(map.getReadingStartedAt());
        assertTrue(ProfileService.isCurrentlyReadingMap(map));
    }

    @Test
    void currentlyReadingFalse_clearsStartedAt() throws Exception {
        UserBookMapEntity map = new UserBookMapEntity();
        map.setStatus(BookActivityStatus.READLIST);
        map.setReadingStartedAt(LocalDate.now());
        map.setCurrentPage(12);
        ActivityDto dto = new ActivityDto();
        dto.setCurrentlyReading(false);

        invokeApply(map, dto);

        assertNull(map.getReadingStartedAt());
        assertFalse(ProfileService.isCurrentlyReadingMap(map));
    }

    @Test
    void pageProgress_legacyMarksCurrentlyReading() throws Exception {
        UserBookMapEntity map = new UserBookMapEntity();
        map.setStatus(BookActivityStatus.READLIST);
        map.setCurrentPage(3);
        ActivityDto dto = new ActivityDto();
        dto.setCurrentPage(3);

        invokeApply(map, dto);

        assertNotNull(map.getReadingStartedAt());
        assertTrue(ProfileService.isCurrentlyReadingMap(map));
    }

    @Test
    void wantToRead_withoutFlag_isNotCurrentlyReading() {
        UserBookMapEntity map = new UserBookMapEntity();
        map.setStatus(BookActivityStatus.READLIST);
        map.setCurrentPage(0);
        assertFalse(ProfileService.isCurrentlyReadingMap(map));
    }

    private static void invokeApply(UserBookMapEntity map, ActivityDto dto) throws Exception {
        Method method = UserActivityService.class.getDeclaredMethod(
                "applyCurrentlyReadingFlag",
                UserBookMapEntity.class,
                ActivityDto.class
        );
        method.setAccessible(true);
        method.invoke(null, map, dto);
    }
}
