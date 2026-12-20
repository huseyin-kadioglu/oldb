package org.hk.flixly.repository;

import org.hk.flixly.model.entity.CatalogMergeProposalEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface CatalogMergeProposalRepository extends JpaRepository<CatalogMergeProposalEntity, Long> {

    List<CatalogMergeProposalEntity> findByStatusOrderByCreatedAtDesc(String status);

    boolean existsBySourceBookIdAndTargetBookIdAndStatus(Long sourceBookId, Long targetBookId, String status);
}
