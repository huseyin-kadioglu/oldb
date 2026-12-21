package org.hk.flixly.repository;

import org.hk.flixly.model.entity.UserLoginDayEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.util.List;

public interface UserLoginDayRepository extends JpaRepository<UserLoginDayEntity, Long> {

    boolean existsByUserIdAndLoginDate(Long userId, LocalDate loginDate);

    java.util.Optional<UserLoginDayEntity> findByUserIdAndLoginDate(Long userId, LocalDate loginDate);

    @Query("""
            SELECT d.loginDate FROM UserLoginDayEntity d
            WHERE d.userId = :userId
            ORDER BY d.loginDate DESC
            """)
    List<LocalDate> findDatesDesc(@Param("userId") Long userId);

    void deleteByUserId(Long userId);
}
