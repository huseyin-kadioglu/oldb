package org.hk.flixly.repository;

import org.hk.flixly.model.entity.ContentReportEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface ContentReportRepository extends JpaRepository<ContentReportEntity, Long> {

    Optional<ContentReportEntity> findByReporterIdAndTargetTypeAndTargetIdAndActiveKey(
            Long reporterId, String targetType, Long targetId, String activeKey);

    boolean existsByReporterIdAndTargetTypeAndTargetIdAndActiveKey(
            Long reporterId, String targetType, Long targetId, String activeKey);

    List<ContentReportEntity> findByStatusOrderByCreatedAtAsc(String status);

    List<ContentReportEntity> findByStatusOrderByCreatedAtDesc(String status);

    long countByStatus(String status);

    void deleteByReporterId(Long reporterId);

    void deleteByReportedUserId(Long reportedUserId);
}
