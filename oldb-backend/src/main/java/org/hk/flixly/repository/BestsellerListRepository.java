package org.hk.flixly.repository;

import org.hk.flixly.model.entity.BestsellerListEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface BestsellerListRepository extends JpaRepository<BestsellerListEntity, Long> {

    List<BestsellerListEntity> findAllByOrderByUpdatedAtDesc();

    List<BestsellerListEntity> findByListTypeOrderByUpdatedAtDesc(String listType);

    Optional<BestsellerListEntity> findFirstByListTypeAndStatusOrderByPeriodEndDescUpdatedAtDesc(
            String listType, String status);
}
