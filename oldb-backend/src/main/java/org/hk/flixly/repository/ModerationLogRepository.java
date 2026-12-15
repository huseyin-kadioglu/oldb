package org.hk.flixly.repository;

import org.hk.flixly.model.entity.ModerationLogEntity;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ModerationLogRepository extends JpaRepository<ModerationLogEntity, Long> {
}
