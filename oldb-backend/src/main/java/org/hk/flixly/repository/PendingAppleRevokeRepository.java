package org.hk.flixly.repository;

import org.hk.flixly.model.entity.PendingAppleRevokeEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface PendingAppleRevokeRepository extends JpaRepository<PendingAppleRevokeEntity, UUID> {

    List<PendingAppleRevokeEntity> findTop50ByOrderByCreatedAtAsc();
}
