package org.hk.flixly.repository;

import org.hk.flixly.model.entity.UserBlockEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface UserBlockRepository extends JpaRepository<UserBlockEntity, Long> {

    Optional<UserBlockEntity> findByBlockerIdAndBlockedId(Long blockerId, Long blockedId);

    boolean existsByBlockerIdAndBlockedId(Long blockerId, Long blockedId);

    List<UserBlockEntity> findByBlockerIdOrderByCreatedAtDesc(Long blockerId);

    void deleteByBlockerIdAndBlockedId(Long blockerId, Long blockedId);

    void deleteByBlockerId(Long blockerId);

    void deleteByBlockedId(Long blockedId);

    @Query("""
            SELECT CASE WHEN COUNT(b) > 0 THEN true ELSE false END
            FROM UserBlockEntity b
            WHERE (b.blockerId = :a AND b.blockedId = :b)
               OR (b.blockerId = :b AND b.blockedId = :a)
            """)
    boolean existsBetween(@Param("a") Long a, @Param("b") Long b);

    @Query("SELECT b.blockedId FROM UserBlockEntity b WHERE b.blockerId = :blockerId")
    List<Long> findBlockedIdsByBlockerId(@Param("blockerId") Long blockerId);

    @Query("""
            SELECT CASE
              WHEN b.blockerId = :viewerId THEN b.blockedId
              ELSE b.blockerId
            END
            FROM UserBlockEntity b
            WHERE b.blockerId = :viewerId OR b.blockedId = :viewerId
            """)
    List<Long> findBlockedPairIds(@Param("viewerId") Long viewerId);
}
